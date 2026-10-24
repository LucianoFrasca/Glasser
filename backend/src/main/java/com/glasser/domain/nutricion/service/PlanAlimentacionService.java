package com.glasser.domain.nutricion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
import com.glasser.domain.nutricion.dto.AlimentoPlanificadoRequest;
import com.glasser.domain.nutricion.dto.AlimentoPlanificadoResponse;
import com.glasser.domain.nutricion.dto.ComidaPlanificadaRequest;
import com.glasser.domain.nutricion.dto.ComidaPlanificadaResponse;
import com.glasser.domain.nutricion.dto.DiaPlanRequest;
import com.glasser.domain.nutricion.dto.DiaPlanResponse;
import com.glasser.domain.nutricion.dto.GuardarPlanAlimentacionRequest;
import com.glasser.domain.nutricion.dto.LimitesAlimento;
import com.glasser.domain.nutricion.dto.LimitesPlanAlimentacion;
import com.glasser.domain.nutricion.dto.MacrosResponse;
import com.glasser.domain.nutricion.dto.PlanAlimentacionResponse;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.AlimentoPlanificadoComida;
import com.glasser.domain.nutricion.entity.ComidaPlanificada;
import com.glasser.domain.nutricion.entity.DiaPlan;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.entity.PlanAlimentacion;
import com.glasser.domain.nutricion.entity.PorcionAlimento;
import com.glasser.domain.nutricion.entity.VersionPlan;
import com.glasser.domain.nutricion.repository.AlimentoPlanificadoComidaRepository;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.DiaPlanRepository;
import com.glasser.domain.nutricion.repository.PlanAlimentacionRepository;
import com.glasser.domain.nutricion.repository.VersionPlanRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plan de alimentación versionado (RF-03). El coach arma las comidas de cada día de la semana por separado.
 * Guardar nunca modifica el pasado: cierra la versión vigente y crea una versión nueva completa, con días,
 * comidas y alimentos de ids nuevos, todo en la misma transacción. Los macros no se guardan por alimento:
 * se calculan como {@code cantidad × macros de la porción}; lo único precalculado son los totales de cada día.
 */
@Service
public class PlanAlimentacionService {

	/** Restricciones únicas que se violan cuando dos guardados del mismo alumno se pisan. */
	private static final Set<String> CONSTRAINTS_DE_CONCURRENCIA = Set.of("uq_plan_alimentacion_alumno",
			"uq_version_plan_numero", "uq_version_plan_vigente");

	/** Última barrera de "nombres de comida únicos por día": la base normaliza mayúsculas distinto que Java. */
	private static final String CONSTRAINT_NOMBRE_DE_COMIDA = "uq_comida_planificada_nombre";
	private static final String MENSAJE_NOMBRES_REPETIDOS = "Hay dos comidas con el mismo nombre en un mismo día. "
			+ "Cada comida tiene que tener un nombre distinto.";
	/** Un alimento inexistente y uno manual ajeno dan exactamente este mismo mensaje. */
	private static final String MENSAJE_ALIMENTO_NO_DISPONIBLE = "Alguno de los alimentos elegidos no existe o no está disponible.";
	private static final String MENSAJE_PORCION_AJENA = "Alguna de las porciones elegidas no corresponde a su alimento.";

	private static final Pattern NOMBRE_SIN_CONTROL = Pattern.compile(LimitesAlimento.SIN_CARACTERES_DE_CONTROL);
	private static final BigDecimal CANTIDAD_MAX = new BigDecimal(LimitesPlanAlimentacion.CANTIDAD_MAX);
	private static final int ESCALA = 2;
	private static final BigDecimal CERO = BigDecimal.ZERO.setScale(ESCALA);
	private static final MacrosResponse SIN_MACROS = new MacrosResponse(CERO, CERO, CERO, CERO);

	private final AlumnoRepository alumnoRepository;
	private final PlanAlimentacionRepository planRepository;
	private final VersionPlanRepository versionRepository;
	private final DiaPlanRepository diaRepository;
	private final ComidaPlanificadaRepository comidaRepository;
	private final AlimentoPlanificadoComidaRepository alimentoPlanificadoRepository;
	private final AlimentoRepository alimentoRepository;
	private final Clock clock;

	public PlanAlimentacionService(AlumnoRepository alumnoRepository, PlanAlimentacionRepository planRepository,
			VersionPlanRepository versionRepository, DiaPlanRepository diaRepository,
			ComidaPlanificadaRepository comidaRepository,
			AlimentoPlanificadoComidaRepository alimentoPlanificadoRepository, AlimentoRepository alimentoRepository,
			Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.planRepository = planRepository;
		this.versionRepository = versionRepository;
		this.diaRepository = diaRepository;
		this.comidaRepository = comidaRepository;
		this.alimentoPlanificadoRepository = alimentoPlanificadoRepository;
		this.alimentoRepository = alimentoRepository;
		this.clock = clock;
	}

	/**
	 * Plan vigente de un alumno del coach. Vacío si el alumno todavía no tiene plan (no es un error: la API
	 * responde 204). Un alumno ajeno, inexistente o dado de baja lanza 404.
	 */
	@Transactional(readOnly = true)
	public Optional<PlanAlimentacionResponse> vigenteDelCoach(UUID coachId, UUID alumnoId) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		return vigenteDe(alumno.getId());
	}

	/** Plan vigente del propio alumno; el {@code alumnoId} sale del token. Vacío si no tiene plan. */
	@Transactional(readOnly = true)
	public Optional<PlanAlimentacionResponse> vigentePropio(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(PlanAlimentacionService::noEstaDeBaja)
				.orElseThrow(RecursoNoEncontradoException::new);
		return vigenteDe(alumno.getId());
	}

	/**
	 * Guarda el plan completo como una versión nueva. Sin plan previo crea el contenedor y la v1; con plan,
	 * cierra la versión vigente y crea la siguiente. El lock sobre la fila del plan serializa guardados
	 * concurrentes del mismo alumno; si no se obtiene a tiempo, responde conflicto.
	 *
	 * @param usuarioId id del usuario del coach (claim {@code sub}): es el creador de sus alimentos MANUAL
	 */
	@Transactional
	public PlanAlimentacionResponse guardar(UUID coachId, UUID usuarioId, UUID alumnoId,
			GuardarPlanAlimentacionRequest request) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		validar(request);
		Map<UUID, Alimento> alimentos = alimentosDisponibles(request, usuarioId);
		List<DiaResuelto> dias = resolver(request, alimentos);

		Instant ahora = clock.instant();
		VersionPlan version;
		try {
			version = abrirNuevaVersion(alumno, ahora);
		}
		catch (PessimisticLockingFailureException e) {
			throw new ConflictoDeConcurrenciaException();
		}
		catch (DataIntegrityViolationException e) {
			if (!CONSTRAINTS_DE_CONCURRENCIA.contains(constraintViolada(e))) {
				throw e;
			}
			throw new ConflictoDeConcurrenciaException();
		}

		List<DiaConComidas> contenido = new ArrayList<>();
		for (DiaResuelto diaResuelto : dias) {
			MacrosResponse totales = diaResuelto.totales();
			DiaPlan dia = new DiaPlan(version, diaResuelto.diaSemana(), totales.kcal(), totales.proteinas(),
					totales.carbohidratos(), totales.grasas());
			List<ComidaConAlimentos> comidas = new ArrayList<>();
			for (int i = 0; i < diaResuelto.comidas().size(); i++) {
				ComidaResuelta comidaResuelta = diaResuelto.comidas().get(i);
				ComidaPlanificada comida = new ComidaPlanificada(dia, comidaResuelta.nombre(), i);
				List<AlimentoPlanificadoComida> items = new ArrayList<>();
				for (int j = 0; j < comidaResuelta.items().size(); j++) {
					ItemResuelto item = comidaResuelta.items().get(j);
					items.add(new AlimentoPlanificadoComida(comida, item.alimento(), item.porcion(), item.cantidad(), j));
				}
				comidas.add(new ComidaConAlimentos(comida, items));
			}
			contenido.add(new DiaConComidas(dia, comidas));
		}
		diaRepository.saveAllAndFlush(contenido.stream().map(DiaConComidas::dia).toList());
		try {
			comidaRepository.saveAllAndFlush(contenido.stream().flatMap(d -> d.comidas().stream())
					.map(ComidaConAlimentos::comida).toList());
		}
		catch (DataIntegrityViolationException e) {
			if (!CONSTRAINT_NOMBRE_DE_COMIDA.equals(constraintViolada(e))) {
				throw e;
			}
			throw new ValidacionException(MENSAJE_NOMBRES_REPETIDOS);
		}
		alimentoPlanificadoRepository.saveAll(contenido.stream().flatMap(d -> d.comidas().stream())
				.flatMap(c -> c.alimentos().stream()).toList());
		return aResponse(version, contenido);
	}

	/**
	 * Cierra la versión vigente (si hay) y crea la siguiente, con flush entre las dos: Hibernate ejecuta los
	 * INSERT antes que los UPDATE, y sin el flush la versión nueva entraría mientras la anterior sigue abierta
	 * y chocaría con el índice de "una sola vigente".
	 */
	private VersionPlan abrirNuevaVersion(Alumno alumno, Instant ahora) {
		Optional<PlanAlimentacion> existente = planRepository.buscarParaGuardar(alumno.getId());
		if (existente.isEmpty()) {
			PlanAlimentacion plan = planRepository.saveAndFlush(new PlanAlimentacion(alumno, ahora));
			return versionRepository.saveAndFlush(new VersionPlan(plan, 1, ahora));
		}
		PlanAlimentacion plan = existente.get();
		int numero = 1;
		Optional<VersionPlan> ultima = versionRepository.findFirstByPlanIdOrderByNumeroDesc(plan.getId());
		if (ultima.isPresent()) {
			VersionPlan anterior = ultima.get();
			numero = anterior.getNumero() + 1;
			if (anterior.estaVigente()) {
				anterior.cerrar(ahora);
				versionRepository.saveAndFlush(anterior);
			}
		}
		return versionRepository.saveAndFlush(new VersionPlan(plan, numero, ahora));
	}

	private Optional<PlanAlimentacionResponse> vigenteDe(UUID alumnoId) {
		return versionRepository.findByPlanAlumnoIdAndFechaFinIsNull(alumnoId).map(version -> {
			Map<UUID, List<AlimentoPlanificadoComida>> alimentosPorComida = alimentoPlanificadoRepository
					.findDeLaVersion(version.getId()).stream()
					.collect(Collectors.groupingBy(a -> a.getComida().getId(), LinkedHashMap::new, Collectors.toList()));
			Map<UUID, List<ComidaConAlimentos>> comidasPorDia = comidaRepository.findDeLaVersion(version.getId())
					.stream()
					.map(c -> new ComidaConAlimentos(c, alimentosPorComida.getOrDefault(c.getId(), List.of())))
					.collect(Collectors.groupingBy(c -> c.comida().getDia().getId(), LinkedHashMap::new,
							Collectors.toList()));
			List<DiaConComidas> contenido = diaRepository.findByVersionId(version.getId()).stream()
					.sorted(Comparator.comparing(DiaPlan::getDiaSemana))
					.map(d -> new DiaConComidas(d, comidasPorDia.getOrDefault(d.getId(), List.of()))).toList();
			return aResponse(version, contenido);
		});
	}

	private Alumno alumnoDelCoach(UUID coachId, UUID alumnoId) {
		return alumnoRepository.findByIdAndCoachId(alumnoId, coachId).filter(PlanAlimentacionService::noEstaDeBaja)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	/** Un alumno dado de baja se trata como inexistente; INVITADO, ACTIVO y PAUSADO tienen plan. */
	private static boolean noEstaDeBaja(Alumno alumno) {
		return alumno.getEstado() != EstadoAlumno.BAJA;
	}

	/**
	 * Los alimentos del request que el coach puede usar: globales o MANUAL creados por él. Uno inexistente y
	 * uno MANUAL de otro usuario no se distinguen.
	 */
	private Map<UUID, Alimento> alimentosDisponibles(GuardarPlanAlimentacionRequest request, UUID usuarioId) {
		Set<UUID> ids = request.dias().stream().flatMap(d -> d.comidas().stream())
				.flatMap(c -> c.alimentos().stream()).map(AlimentoPlanificadoRequest::alimentoId)
				.collect(Collectors.toCollection(LinkedHashSet::new));
		if (ids.isEmpty()) {
			return Map.of();
		}
		Map<UUID, Alimento> disponibles = alimentoRepository.findVisiblesConPorcionesByIdIn(ids, usuarioId).stream()
				.collect(Collectors.toMap(Alimento::getId, Function.identity()));
		if (!disponibles.keySet().containsAll(ids)) {
			throw new ValidacionException(MENSAJE_ALIMENTO_NO_DISPONIBLE);
		}
		return disponibles;
	}

	/** Resuelve cada alimento con su porción y calcula los totales de cada día, en orden de semana. */
	private static List<DiaResuelto> resolver(GuardarPlanAlimentacionRequest request, Map<UUID, Alimento> alimentos) {
		return request.dias().stream().sorted(Comparator.comparing(DiaPlanRequest::diaSemana)).map(dia -> {
			List<ComidaResuelta> comidas = dia.comidas().stream().map(comida -> {
				List<ItemResuelto> items = comida.alimentos().stream()
						.map(item -> resolver(item, alimentos.get(item.alimentoId()))).toList();
				return new ComidaResuelta(comida.nombre().strip(), items);
			}).toList();
			MacrosResponse totales = comidas.stream().flatMap(c -> c.items().stream())
					.map(item -> macrosDe(item.porcion(), item.cantidad())).reduce(SIN_MACROS,
							PlanAlimentacionService::sumar);
			return new DiaResuelto(dia.diaSemana(), comidas, totales);
		}).toList();
	}

	private static ItemResuelto resolver(AlimentoPlanificadoRequest item, Alimento alimento) {
		PorcionAlimento porcion = alimento.getPorciones().stream().filter(p -> p.getId().equals(item.porcionId()))
				.findFirst().orElseThrow(() -> new ValidacionException(MENSAJE_PORCION_AJENA));
		return new ItemResuelto(alimento, porcion, item.cantidad().setScale(ESCALA, RoundingMode.HALF_UP));
	}

	/** {@code cantidad × macros de la porción}, con 2 decimales. */
	private static MacrosResponse macrosDe(PorcionAlimento porcion, BigDecimal cantidad) {
		return new MacrosResponse(multiplicar(cantidad, porcion.getKcal()), multiplicar(cantidad, porcion.getProteinas()),
				multiplicar(cantidad, porcion.getCarbohidratos()), multiplicar(cantidad, porcion.getGrasas()));
	}

	private static BigDecimal multiplicar(BigDecimal cantidad, BigDecimal macro) {
		return cantidad.multiply(macro).setScale(ESCALA, RoundingMode.HALF_UP);
	}

	private static MacrosResponse sumar(MacrosResponse a, MacrosResponse b) {
		return new MacrosResponse(a.kcal().add(b.kcal()), a.proteinas().add(b.proteinas()),
				a.carbohidratos().add(b.carbohidratos()), a.grasas().add(b.grasas()));
	}

	// ---- Reglas de negocio (RF-03) ----

	private static void validar(GuardarPlanAlimentacionRequest request) {
		List<DiaPlanRequest> dias = request == null ? null : request.dias();
		if (dias == null || dias.size() < LimitesPlanAlimentacion.DIAS_MIN
				|| dias.size() > LimitesPlanAlimentacion.DIAS_MAX) {
			throw new ValidacionException("El plan tiene que tener entre " + LimitesPlanAlimentacion.DIAS_MIN + " y "
					+ LimitesPlanAlimentacion.DIAS_MAX + " días.");
		}
		Set<DiaSemana> diasVistos = EnumSet.noneOf(DiaSemana.class);
		boolean hayComidas = false;
		for (int i = 0; i < dias.size(); i++) {
			DiaPlanRequest dia = dias.get(i);
			int numeroDeDia = i + 1;
			if (dia == null || dia.diaSemana() == null) {
				throw new ValidacionException("Indicá el día de la semana del día " + numeroDeDia + ".");
			}
			if (!diasVistos.add(dia.diaSemana())) {
				throw new ValidacionException("El día " + numeroDeDia
						+ " repite un día de la semana. Cada día de la semana puede aparecer una sola vez.");
			}
			validarComidas(dia, numeroDeDia);
			hayComidas |= !dia.comidas().isEmpty();
		}
		if (!hayComidas) {
			throw new ValidacionException("Cargá al menos una comida en algún día de la semana.");
		}
	}

	private static void validarComidas(DiaPlanRequest dia, int numeroDeDia) {
		List<ComidaPlanificadaRequest> comidas = dia.comidas();
		if (comidas == null) {
			throw new ValidacionException("Indicá las comidas del día " + numeroDeDia + " (puede quedar sin comidas).");
		}
		if (comidas.size() > LimitesPlanAlimentacion.COMIDAS_POR_DIA_MAX) {
			throw new ValidacionException("El día " + numeroDeDia + " no puede tener más de "
					+ LimitesPlanAlimentacion.COMIDAS_POR_DIA_MAX + " comidas.");
		}
		Set<String> nombresVistos = new HashSet<>();
		for (int j = 0; j < comidas.size(); j++) {
			ComidaPlanificadaRequest comida = comidas.get(j);
			String donde = "comida " + (j + 1) + " del día " + numeroDeDia;
			if (comida == null) {
				throw new ValidacionException("La " + donde + " está vacía.");
			}
			validarNombre(comida.nombre(), donde, nombresVistos);
			validarAlimentos(comida.alimentos(), donde);
		}
	}

	private static void validarNombre(String nombreCrudo, String donde, Set<String> nombresVistos) {
		String nombre = nombreCrudo == null ? "" : nombreCrudo.strip();
		if (nombre.isEmpty() || nombre.length() > LimitesPlanAlimentacion.NOMBRE_COMIDA_MAX) {
			throw new ValidacionException("El nombre de la " + donde + " tiene que tener entre 1 y "
					+ LimitesPlanAlimentacion.NOMBRE_COMIDA_MAX + " caracteres.");
		}
		// strip() no saca el espacio no separable (U+00A0): un nombre solo de espacios se vería vacío.
		if (nombre.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))) {
			throw new ValidacionException("El nombre de la " + donde + " no puede estar vacío.");
		}
		// Se chequea el texto crudo: strip() sacaría un tabulador o un salto de línea de las puntas.
		if (!NOMBRE_SIN_CONTROL.matcher(nombreCrudo).matches()) {
			throw new ValidacionException("El nombre de la " + donde + " tiene caracteres no permitidos.");
		}
		if (!nombresVistos.add(nombre.toLowerCase(Locale.ROOT))) {
			throw new ValidacionException(MENSAJE_NOMBRES_REPETIDOS);
		}
	}

	private static void validarAlimentos(List<AlimentoPlanificadoRequest> alimentos, String donde) {
		if (alimentos == null || alimentos.size() < LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MIN) {
			throw new ValidacionException("La " + donde + " tiene que tener al menos un alimento.");
		}
		if (alimentos.size() > LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MAX) {
			throw new ValidacionException("La " + donde + " no puede tener más de "
					+ LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MAX + " alimentos.");
		}
		Set<UUID> alimentosVistos = new HashSet<>();
		for (int k = 0; k < alimentos.size(); k++) {
			AlimentoPlanificadoRequest item = alimentos.get(k);
			if (item == null || item.alimentoId() == null || item.porcionId() == null || item.cantidad() == null) {
				throw new ValidacionException("Completá los datos del alimento " + (k + 1) + " de la " + donde + ".");
			}
			BigDecimal cantidad = item.cantidad();
			if (cantidad.signum() <= 0 || cantidad.compareTo(CANTIDAD_MAX) > 0
					|| cantidad.stripTrailingZeros().scale() > LimitesPlanAlimentacion.CANTIDAD_DECIMALES) {
				throw new ValidacionException("La cantidad del alimento " + (k + 1) + " de la " + donde
						+ " tiene que ser mayor a 0, de hasta " + LimitesPlanAlimentacion.CANTIDAD_MAX
						+ " y con 2 decimales como máximo.");
			}
			if (!alimentosVistos.add(item.alimentoId())) {
				throw new ValidacionException("La " + donde + " repite un alimento. Sumá la cantidad en una sola línea.");
			}
		}
	}

	/** Nombre de la restricción violada, o null si la base no lo informa. */
	private static String constraintViolada(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve ? cve.getConstraintName() : null;
	}

	// ---- Mapeo a DTO ----

	private record ItemResuelto(Alimento alimento, PorcionAlimento porcion, BigDecimal cantidad) {
	}

	private record ComidaResuelta(String nombre, List<ItemResuelto> items) {
	}

	private record DiaResuelto(DiaSemana diaSemana, List<ComidaResuelta> comidas, MacrosResponse totales) {
	}

	/** Una comida con sus alimentos, ya ordenados; evita navegar colecciones lazy de las entidades. */
	private record ComidaConAlimentos(ComidaPlanificada comida, List<AlimentoPlanificadoComida> alimentos) {
	}

	private record DiaConComidas(DiaPlan dia, List<ComidaConAlimentos> comidas) {
	}

	private static PlanAlimentacionResponse aResponse(VersionPlan version, List<DiaConComidas> contenido) {
		List<DiaPlanResponse> dias = contenido.stream().map(d -> new DiaPlanResponse(d.dia().getId(),
				d.dia().getDiaSemana(),
				new MacrosResponse(d.dia().getKcal(), d.dia().getProteinas(), d.dia().getCarbohidratos(),
						d.dia().getGrasas()),
				d.comidas().stream().map(PlanAlimentacionService::aResponse).toList())).toList();
		return new PlanAlimentacionResponse(version.getId(), version.getNumero(), version.getFechaInicio(), dias);
	}

	private static ComidaPlanificadaResponse aResponse(ComidaConAlimentos c) {
		return new ComidaPlanificadaResponse(c.comida().getId(), c.comida().getNombre(),
				c.alimentos().stream().map(PlanAlimentacionService::aResponse).toList());
	}

	private static AlimentoPlanificadoResponse aResponse(AlimentoPlanificadoComida a) {
		Alimento alimento = a.getAlimento();
		PorcionAlimento porcion = a.getPorcion();
		return new AlimentoPlanificadoResponse(a.getId(), alimento.getId(), alimento.getNombre(), alimento.getMarca(),
				porcion.getId(), porcion.getDescripcion(), porcion.getGramos(), a.getCantidad(),
				macrosDe(porcion, a.getCantidad()));
	}
}
