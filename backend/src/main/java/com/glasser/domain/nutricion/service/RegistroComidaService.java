package com.glasser.domain.nutricion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.nutricion.dto.AlimentoConsumidoRequest;
import com.glasser.domain.nutricion.dto.AlimentoConsumidoResponse;
import com.glasser.domain.nutricion.dto.ComparativoDiaResponse;
import com.glasser.domain.nutricion.dto.LimitesPlanAlimentacion;
import com.glasser.domain.nutricion.dto.LimitesRegistroComida;
import com.glasser.domain.nutricion.dto.MacrosResponse;
import com.glasser.domain.nutricion.dto.RegistrarComidaRequest;
import com.glasser.domain.nutricion.dto.RegistroComidaResponse;
import com.glasser.domain.nutricion.dto.RegistrosDelDiaResponse;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.AlimentoConsumido;
import com.glasser.domain.nutricion.entity.AlimentoPlanificadoComida;
import com.glasser.domain.nutricion.entity.ComidaPlanificada;
import com.glasser.domain.nutricion.entity.DiaPlan;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.entity.ModalidadRegistroComida;
import com.glasser.domain.nutricion.entity.PorcionAlimento;
import com.glasser.domain.nutricion.entity.RegistroComida;
import com.glasser.domain.nutricion.entity.RegistroLibreComida;
import com.glasser.domain.nutricion.repository.AlimentoConsumidoRepository;
import com.glasser.domain.nutricion.repository.AlimentoPlanificadoComidaRepository;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.DiaPlanRepository;
import com.glasser.domain.nutricion.repository.RegistroComidaRepository;
import com.glasser.domain.nutricion.repository.RegistroLibreComidaRepository;
import com.glasser.domain.nutricion.repository.VersionPlanRepository;
import com.glasser.shared.error.ComidaYaRegistradaException;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.LimiteDeRegistrosDeComidaException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro de comidas del propio alumno (RF-03). El {@code alumnoId} sale siempre del token. El registro acepta
 * un id generado en el dispositivo (D-10): repetirlo devuelve el registro existente sin duplicarlo ni
 * modificarlo. Los macros no se guardan: se calculan como {@code cantidad × macros de la porción} (regla 5) y en
 * una comida LIBRE son {@code null}, no 0.
 */
@Service
public class RegistroComidaService {

	private static final String MENSAJE_ALIMENTO_NO_DISPONIBLE = "Alguno de los alimentos elegidos no existe o no está disponible.";
	private static final String MENSAJE_PORCION_AJENA = "Alguna de las porciones elegidas no corresponde a su alimento.";
	private static final Pattern SIN_CONTROL = Pattern.compile(LimitesRegistroComida.SIN_CARACTERES_DE_CONTROL);
	private static final BigDecimal CANTIDAD_MAX = new BigDecimal(LimitesPlanAlimentacion.CANTIDAD_MAX);
	private static final int ESCALA = 2;

	private final AlumnoRepository alumnoRepository;
	private final RegistroComidaRepository registroRepository;
	private final AlimentoConsumidoRepository consumidoRepository;
	private final RegistroLibreComidaRepository libreRepository;
	private final ComidaPlanificadaRepository comidaRepository;
	private final AlimentoPlanificadoComidaRepository planificadoRepository;
	private final AlimentoRepository alimentoRepository;
	private final VersionPlanRepository versionRepository;
	private final DiaPlanRepository diaRepository;
	private final EventoActividadService eventoService;
	private final Clock clock;

	public RegistroComidaService(AlumnoRepository alumnoRepository, RegistroComidaRepository registroRepository,
			AlimentoConsumidoRepository consumidoRepository, RegistroLibreComidaRepository libreRepository,
			ComidaPlanificadaRepository comidaRepository, AlimentoPlanificadoComidaRepository planificadoRepository,
			AlimentoRepository alimentoRepository, VersionPlanRepository versionRepository,
			DiaPlanRepository diaRepository, EventoActividadService eventoService, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.registroRepository = registroRepository;
		this.consumidoRepository = consumidoRepository;
		this.libreRepository = libreRepository;
		this.comidaRepository = comidaRepository;
		this.planificadoRepository = planificadoRepository;
		this.alimentoRepository = alimentoRepository;
		this.versionRepository = versionRepository;
		this.diaRepository = diaRepository;
		this.eventoService = eventoService;
		this.clock = clock;
	}

	/**
	 * Registra una comida del plan del alumno. Si el id ya existe para este alumno devuelve ese registro sin
	 * tocarlo; si es de otro alumno responde como si no existiera. La comida tiene que ser del plan del alumno,
	 * de la versión vigente o de una cerrada (un registro hecho sin conexión con la versión anterior tiene que
	 * poder sincronizarse), y la fecha tiene que caer en el día de la semana de esa comida. Una comida y fecha
	 * ya registradas con otro id responden conflicto. Dos pedidos simultáneos con el mismo id crean un solo
	 * registro.
	 *
	 * @param usuarioId id del usuario del alumno (claim {@code sub}): dueño de sus alimentos MANUAL
	 */
	@Transactional
	public ResultadoDeAlta<RegistroComidaResponse> registrar(UUID alumnoId, UUID usuarioId,
			RegistrarComidaRequest request) {
		// El lock serializa los registros del alumno: el tope por fecha deja de ser blando.
		bloquearAlumnoConConsentimiento(alumnoId);
		validar(request);
		LocalDate fecha = fechaValida(request.fecha());
		if (fecha.isBefore(LocalDate.now(clock).minusDays(LimitesRegistroComida.DIAS_DE_PASADO_MAX))) {
			throw new ValidacionException("Solo podés registrar comidas de los últimos "
					+ LimitesRegistroComida.DIAS_DE_PASADO_MAX + " días.");
		}

		Optional<RegistroComida> existente = registroRepository.findByIdAndAlumnoId(request.id(), alumnoId);
		if (existente.isPresent()) {
			return new ResultadoDeAlta<>(armarRespuestas(List.of(existente.get())).get(0), false);
		}
		ComidaPlanificada comida = comidaRepository.findDelAlumno(request.comidaPlanificadaId(), alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		if (comida.getDia().getDiaSemana() != diaDeLaSemana(fecha)) {
			throw new ValidacionException("La fecha no corresponde al día de la semana de esa comida.");
		}
		if (registroRepository.existsByAlumnoIdAndComidaIdAndFecha(alumnoId, comida.getId(), fecha)) {
			throw new ComidaYaRegistradaException();
		}
		if (registroRepository.countByAlumnoIdAndFecha(alumnoId, fecha) >= LimitesRegistroComida.REGISTROS_POR_FECHA_MAX) {
			throw new LimiteDeRegistrosDeComidaException();
		}
		List<ConsumoResuelto> consumos = resolverConsumos(request, comida, usuarioId);

		int insertados = registroRepository.insertarSiNoExiste(request.id(), alumnoId, comida.getId(), fecha,
				request.modalidad().name(), ahora());
		// Sin filas insertadas hubo una restricción única: si el registro es del alumno lo ganó otro pedido igual y
		// se devuelve; si no, es la misma comida y fecha con otro id (conflicto) o un id de otro alumno (404).
		RegistroComida registro = registroRepository.findByIdAndAlumnoId(request.id(), alumnoId).orElse(null);
		if (registro == null) {
			if (registroRepository.existsByAlumnoIdAndComidaIdAndFecha(alumnoId, comida.getId(), fecha)) {
				throw new ComidaYaRegistradaException();
			}
			throw new RecursoNoEncontradoException();
		}
		if (insertados == 1) {
			guardarContenido(registro, request, consumos);
			eventoService.registrarEnFecha(alumnoId, TipoEvento.COMIDA_REGISTRADA, request.id(), fecha);
		}
		return new ResultadoDeAlta<>(armarRespuestas(List.of(registro)).get(0), insertados == 1);
	}

	/**
	 * Lo que el alumno registró en una fecha, con el comparativo del día: lo asignado por el plan contra lo
	 * consumido en las comidas registradas.
	 */
	@Transactional(readOnly = true)
	public RegistrosDelDiaResponse delDia(UUID alumnoId, LocalDate fechaCruda) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		if (fechaCruda == null) {
			throw new ValidacionException("Indicá de qué día querés ver las comidas.");
		}
		LocalDate fecha = fechaValida(fechaCruda);

		List<RegistroComida> registros = registroRepository.findDelDia(alumnoId, fecha);
		List<RegistroComidaResponse> respuestas = armarRespuestas(registros);
		MacrosResponse consumido = respuestas.stream().map(RegistroComidaResponse::consumido)
				.filter(c -> c != null).reduce(CalculoDeMacros.SIN_MACROS, CalculoDeMacros::sumar);
		return new RegistrosDelDiaResponse(fecha, respuestas,
				new ComparativoDiaResponse(asignadoDelDia(alumnoId, fecha, registros), consumido));
	}

	/**
	 * Totales del día del plan. Con registros, el de la versión más nueva entre las comidas registradas (la que el
	 * alumno estaba siguiendo); sin registros, el de la última versión que empezó hasta el final de esa fecha.
	 */
	private MacrosResponse asignadoDelDia(UUID alumnoId, LocalDate fecha, List<RegistroComida> registros) {
		Optional<DiaPlan> dia = registros.stream().map(r -> r.getComida().getDia())
				.max(Comparator.comparingInt(d -> d.getVersion().getNumero()));
		if (dia.isEmpty()) {
			Instant finDelDia = fecha.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
			dia = versionRepository.findFirstByPlanAlumnoIdAndFechaInicioLessThanOrderByNumeroDesc(alumnoId, finDelDia)
					.flatMap(v -> diaRepository.findByVersionIdAndDiaSemana(v.getId(), diaDeLaSemana(fecha)));
		}
		return dia.map(d -> new MacrosResponse(d.getKcal(), d.getProteinas(), d.getCarbohidratos(), d.getGrasas()))
				.orElse(null);
	}

	// ---- Contenido del registro ----

	private void guardarContenido(RegistroComida registro, RegistrarComidaRequest request,
			List<ConsumoResuelto> consumos) {
		switch (request.modalidad()) {
			case EDITADO, REEMPLAZADO -> {
				List<AlimentoConsumido> filas = new ArrayList<>();
				for (int i = 0; i < consumos.size(); i++) {
					ConsumoResuelto c = consumos.get(i);
					filas.add(new AlimentoConsumido(registro, c.alimento(), c.porcion(), c.cantidad(), i));
				}
				consumidoRepository.saveAll(filas);
			}
			case LIBRE -> libreRepository.save(new RegistroLibreComida(registro, request.descripcion().strip()));
			case PLAN_COMPLETO -> {
				// Lo consumido es lo planificado: la comida es inmutable, no hace falta copiarla.
			}
		}
	}

	/**
	 * Resuelve los alimentos de un registro EDITADO o REEMPLAZADO contra los disponibles del alumno y contra lo
	 * planificado. EDITADO: todos los alimentos son de la comida y algo cambia (un alimento menos o una cantidad o
	 * porción distinta). REEMPLAZADO: al menos un alimento no es de la comida.
	 */
	private List<ConsumoResuelto> resolverConsumos(RegistrarComidaRequest request, ComidaPlanificada comida,
			UUID usuarioId) {
		ModalidadRegistroComida modalidad = request.modalidad();
		if (modalidad != ModalidadRegistroComida.EDITADO && modalidad != ModalidadRegistroComida.REEMPLAZADO) {
			return List.of();
		}
		List<AlimentoConsumidoRequest> items = request.alimentos();
		Set<UUID> ids = items.stream().map(AlimentoConsumidoRequest::alimentoId)
				.collect(Collectors.toCollection(LinkedHashSet::new));
		Map<UUID, AlimentoPlanificadoComida> planificados = planificadoRepository
				.findDeLasComidas(List.of(comida.getId())).stream()
				.collect(Collectors.toMap(a -> a.getAlimento().getId(), Function.identity()));
		// Disponibles: los visibles para el alumno mas los de esta comida, que el plan del coach dueno ya autorizo
		// (puede ser un MANUAL del coach, que el alumno no ve en su catalogo).
		Map<UUID, Alimento> disponibles = new HashMap<>(
				alimentoRepository.findVisiblesConPorcionesByIdIn(ids, usuarioId).stream()
						.collect(Collectors.toMap(Alimento::getId, Function.identity())));
		planificados.forEach((id, plan) -> disponibles.putIfAbsent(id, plan.getAlimento()));
		if (!disponibles.keySet().containsAll(ids)) {
			throw new ValidacionException(MENSAJE_ALIMENTO_NO_DISPONIBLE);
		}
		List<ConsumoResuelto> consumos = items.stream().map(item -> {
			Alimento alimento = disponibles.get(item.alimentoId());
			PorcionAlimento porcion = alimento.getPorciones().stream()
					.filter(p -> p.getId().equals(item.porcionId())).findFirst()
					.orElseThrow(() -> new ValidacionException(MENSAJE_PORCION_AJENA));
			return new ConsumoResuelto(alimento, porcion, item.cantidad().setScale(ESCALA, RoundingMode.HALF_UP));
		}).toList();

		boolean hayAlimentoNuevo = !planificados.keySet().containsAll(ids);
		if (modalidad == ModalidadRegistroComida.REEMPLAZADO && !hayAlimentoNuevo) {
			throw new ValidacionException("Todos los alimentos son los de la comida del plan. Registrala como "
					+ "editada o como lo asignado.");
		}
		if (modalidad == ModalidadRegistroComida.EDITADO) {
			if (hayAlimentoNuevo) {
				throw new ValidacionException("Una comida editada solo puede tener alimentos del plan. Si comiste "
						+ "otros, registrala como reemplazada.");
			}
			boolean cambia = consumos.size() < planificados.size() || consumos.stream().anyMatch(c -> {
				AlimentoPlanificadoComida plan = planificados.get(c.alimento().getId());
				return !plan.getPorcion().getId().equals(c.porcion().getId())
						|| plan.getCantidad().compareTo(c.cantidad()) != 0;
			});
			if (!cambia) {
				throw new ValidacionException("Las cantidades son las del plan. Registrala como lo asignado.");
			}
		}
		return consumos;
	}

	// ---- Armado de respuestas (macros calculados, nunca guardados) ----

	/** Arma las respuestas de varios registros con una consulta por tipo de dato (sin N+1). */
	private List<RegistroComidaResponse> armarRespuestas(List<RegistroComida> registros) {
		if (registros.isEmpty()) {
			return List.of();
		}
		Set<UUID> idsRegistro = registros.stream().map(RegistroComida::getId).collect(Collectors.toSet());
		Set<UUID> idsComida = registros.stream().map(r -> r.getComida().getId()).collect(Collectors.toSet());
		Map<UUID, List<AlimentoPlanificadoComida>> planificados = planificadoRepository.findDeLasComidas(idsComida)
				.stream().collect(Collectors.groupingBy(a -> a.getComida().getId()));
		Map<UUID, List<AlimentoConsumido>> consumidos = consumidoRepository.findDeLosRegistros(idsRegistro).stream()
				.collect(Collectors.groupingBy(a -> a.getRegistro().getId()));
		Map<UUID, String> libres = libreRepository.findByRegistroIdIn(idsRegistro).stream()
				.collect(Collectors.toMap(l -> l.getRegistro().getId(), RegistroLibreComida::getDescripcion));

		return registros.stream().map(r -> {
			List<AlimentoPlanificadoComida> delPlan = planificados.getOrDefault(r.getComida().getId(), List.of());
			MacrosResponse asignado = delPlan.stream()
					.map(a -> CalculoDeMacros.macrosDe(a.getPorcion(), a.getCantidad()))
					.reduce(CalculoDeMacros.SIN_MACROS, CalculoDeMacros::sumar);
			List<AlimentoConsumidoResponse> alimentos = switch (r.getModalidad()) {
				case PLAN_COMPLETO -> delPlan.stream()
						.map(a -> aResponse(a.getAlimento(), a.getPorcion(), a.getCantidad())).toList();
				case EDITADO, REEMPLAZADO -> consumidos.getOrDefault(r.getId(), List.of()).stream()
						.map(a -> aResponse(a.getAlimento(), a.getPorcion(), a.getCantidad())).toList();
				case LIBRE -> List.of();
			};
			// En LIBRE los macros son null: la comida cuenta como registrada pero no suma (regla 5).
			MacrosResponse consumido = r.getModalidad() == ModalidadRegistroComida.LIBRE ? null
					: alimentos.stream().map(AlimentoConsumidoResponse::macros)
							.reduce(CalculoDeMacros.SIN_MACROS, CalculoDeMacros::sumar);
			return new RegistroComidaResponse(r.getId(), r.getComida().getId(), r.getComida().getNombre(), r.getFecha(),
					r.getModalidad(), libres.get(r.getId()), alimentos, asignado, consumido, r.getCreadoEn());
		}).toList();
	}

	private static AlimentoConsumidoResponse aResponse(Alimento alimento, PorcionAlimento porcion, BigDecimal cantidad) {
		return new AlimentoConsumidoResponse(alimento.getId(), alimento.getNombre(), alimento.getMarca(),
				porcion.getId(), porcion.getDescripcion(), porcion.getGramos(), cantidad,
				CalculoDeMacros.macrosDe(porcion, cantidad));
	}

	// ---- Reglas de negocio (RF-03) ----

	/**
	 * Como {@link #exigirAlumnoNoDadoDeBaja} pero con lock de escritura; un lock vencido responde 409. Registrar una
	 * comida es recolectar datos de alimentación: sin consentimiento aceptado se rechaza con 409 (RNF-27).
	 */
	private void bloquearAlumnoConConsentimiento(UUID alumnoId) {
		Alumno alumno;
		try {
			alumno = alumnoRepository.buscarParaRegistrar(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
					.orElseThrow(RecursoNoEncontradoException::new);
		}
		catch (PessimisticLockingFailureException e) {
			throw new ConflictoDeConcurrenciaException();
		}
		if (alumno.getConsentimientoEn() == null) {
			throw new ConsentimientoRequeridoException();
		}
	}

	/** Un alumno dado de baja se trata como inexistente; INVITADO, ACTIVO y PAUSADO registran comidas. */
	private void exigirAlumnoNoDadoDeBaja(UUID alumnoId) {
		alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	private Instant ahora() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}

	/** Una fecha del cliente no puede ir más de un día adelante de la del servidor ni antes del piso fijo. */
	private LocalDate fechaValida(LocalDate fecha) {
		if (fecha.isAfter(LocalDate.now(clock).plusDays(LimitesRegistroComida.DIAS_DE_FUTURO_MAX))) {
			throw new ValidacionException("La fecha no puede estar en el futuro.");
		}
		if (fecha.isBefore(LimitesRegistroComida.FECHA_MINIMA)) {
			throw new ValidacionException("La fecha no puede ser anterior a 2020.");
		}
		return fecha;
	}

	private static DiaSemana diaDeLaSemana(LocalDate fecha) {
		// DayOfWeek y DiaSemana empiezan los dos en lunes.
		return DiaSemana.values()[fecha.getDayOfWeek().ordinal()];
	}

	private static void validar(RegistrarComidaRequest request) {
		if (request == null || request.id() == null || request.comidaPlanificadaId() == null
				|| request.fecha() == null || request.modalidad() == null) {
			throw new ValidacionException("Completá los datos de la comida.");
		}
		List<AlimentoConsumidoRequest> alimentos = request.alimentos();
		boolean sinAlimentos = alimentos == null || alimentos.isEmpty();
		switch (request.modalidad()) {
			case PLAN_COMPLETO -> {
				exigirSinAlimentos(sinAlimentos);
				exigirSinDescripcion(request.descripcion());
			}
			case LIBRE -> {
				exigirSinAlimentos(sinAlimentos);
				validarDescripcion(request.descripcion());
			}
			case EDITADO, REEMPLAZADO -> {
				exigirSinDescripcion(request.descripcion());
				validarAlimentos(alimentos);
			}
		}
	}

	private static void exigirSinAlimentos(boolean sinAlimentos) {
		if (!sinAlimentos) {
			throw new ValidacionException("Esta forma de registrar la comida no lleva alimentos.");
		}
	}

	private static void exigirSinDescripcion(String descripcion) {
		if (descripcion != null && !descripcion.isBlank()) {
			throw new ValidacionException("La descripción es solo para las comidas libres.");
		}
	}

	private static void validarDescripcion(String descripcionCruda) {
		String descripcion = descripcionCruda == null ? "" : descripcionCruda.strip();
		if (descripcion.isEmpty()) {
			throw new ValidacionException("Contanos qué comiste.");
		}
		if (descripcion.length() > LimitesRegistroComida.DESCRIPCION_MAX) {
			throw new ValidacionException("La descripción no puede pasar de " + LimitesRegistroComida.DESCRIPCION_MAX
					+ " caracteres.");
		}
		// Se chequea el texto crudo: strip() sacaría un tabulador o un salto de línea de las puntas.
		if (!SIN_CONTROL.matcher(descripcionCruda).matches()) {
			throw new ValidacionException("La descripción tiene caracteres no permitidos.");
		}
	}

	private static void validarAlimentos(List<AlimentoConsumidoRequest> alimentos) {
		if (alimentos == null || alimentos.isEmpty()) {
			throw new ValidacionException("Indicá los alimentos que comiste.");
		}
		if (alimentos.size() > LimitesRegistroComida.ALIMENTOS_MAX) {
			throw new ValidacionException("No puede haber más de " + LimitesRegistroComida.ALIMENTOS_MAX
					+ " alimentos.");
		}
		Set<UUID> vistos = new HashSet<>();
		for (int k = 0; k < alimentos.size(); k++) {
			AlimentoConsumidoRequest item = alimentos.get(k);
			if (item == null || item.alimentoId() == null || item.porcionId() == null || item.cantidad() == null) {
				throw new ValidacionException("Completá los datos del alimento " + (k + 1) + ".");
			}
			BigDecimal cantidad = item.cantidad();
			if (cantidad.signum() <= 0 || cantidad.compareTo(CANTIDAD_MAX) > 0
					|| cantidad.stripTrailingZeros().scale() > LimitesPlanAlimentacion.CANTIDAD_DECIMALES) {
				throw new ValidacionException("La cantidad del alimento " + (k + 1) + " tiene que ser mayor a 0, de hasta "
						+ LimitesPlanAlimentacion.CANTIDAD_MAX + " y con 2 decimales como máximo.");
			}
			if (!vistos.add(item.alimentoId())) {
				throw new ValidacionException("Repetiste un alimento. Sumá la cantidad en una sola línea.");
			}
		}
	}

	private record ConsumoResuelto(Alimento alimento, PorcionAlimento porcion, BigDecimal cantidad) {
	}
}
