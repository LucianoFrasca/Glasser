package com.glasser.domain.entrenamiento.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.entrenamiento.dto.EntrenamientoResponse;
import com.glasser.domain.entrenamiento.dto.EntrenamientosPaginaResponse;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.dto.FinalizarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.IniciarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.LimitesEntrenamiento;
import com.glasser.domain.entrenamiento.dto.RegistrarSerieRequest;
import com.glasser.domain.entrenamiento.dto.SerieResponse;
import com.glasser.domain.entrenamiento.entity.EntrenamientoRealizado;
import com.glasser.domain.entrenamiento.entity.EstadoEntrenamiento;
import com.glasser.domain.entrenamiento.entity.SerieRealizada;
import com.glasser.domain.entrenamiento.repository.EntrenamientoRepository;
import com.glasser.domain.entrenamiento.repository.SerieRealizadaRepository;
import com.glasser.domain.rutina.entity.DiaRutina;
import com.glasser.domain.rutina.entity.EjercicioRutina;
import com.glasser.domain.rutina.repository.DiaRutinaRepository;
import com.glasser.domain.rutina.repository.EjercicioRutinaRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.EntrenamientoFinalizadoException;
import com.glasser.shared.error.LimiteDeEntrenamientosException;
import com.glasser.shared.error.OrdenDeSerieRepetidoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sesiones de entrenamiento y series del propio alumno (RF-01). El {@code alumnoId} sale siempre del
 * token. Todo lo que el alumno crea acepta un id generado en el dispositivo (D-10): repetir el mismo
 * request devuelve el recurso existente sin duplicarlo ni modificarlo. Una sesión apunta a la versión de
 * rutina con la que se hizo, que se deriva del día y puede estar ya cerrada (regla 4).
 */
@Service
public class EntrenamientoService {

	/** Máximo de entrenamientos por página del historial; el controller rechaza con 400 un {@code size} mayor. */
	public static final int TAMANIO_MAXIMO = 50;

	/** Última página que se acepta; el controller rechaza con 400 una mayor (ver {@code EjercicioService}). */
	public static final int PAGINA_MAXIMA = 1_000;

	private static final int ESCALA_PESO = 2;

	/** Nombre que PostgreSQL le da a la PK de {@code serie_realizada} (V6 no la nombra). */
	private static final String CONSTRAINT_PK_SERIE = "serie_realizada_pkey";

	private final AlumnoRepository alumnoRepository;
	private final EntrenamientoRepository entrenamientoRepository;
	private final SerieRealizadaRepository serieRepository;
	private final DiaRutinaRepository diaRutinaRepository;
	private final EjercicioRutinaRepository ejercicioRutinaRepository;
	private final EjercicioRepository ejercicioRepository;
	private final EventoActividadService eventoService;
	private final Clock clock;

	public EntrenamientoService(AlumnoRepository alumnoRepository, EntrenamientoRepository entrenamientoRepository,
			SerieRealizadaRepository serieRepository, DiaRutinaRepository diaRutinaRepository,
			EjercicioRutinaRepository ejercicioRutinaRepository, EjercicioRepository ejercicioRepository,
			EventoActividadService eventoService, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.entrenamientoRepository = entrenamientoRepository;
		this.serieRepository = serieRepository;
		this.diaRutinaRepository = diaRutinaRepository;
		this.ejercicioRutinaRepository = ejercicioRutinaRepository;
		this.ejercicioRepository = ejercicioRepository;
		this.eventoService = eventoService;
		this.clock = clock;
	}

	/**
	 * Empieza una sesión. Si el id ya existe para este alumno devuelve esa sesión sin tocarla; si es de otro
	 * alumno responde como si no existiera. El día tiene que ser de la rutina del alumno, de la versión
	 * vigente o de una ya cerrada: una sesión hecha sin conexión con la versión anterior tiene que poder
	 * sincronizarse. Dos pedidos simultáneos con el mismo id crean una sola sesión. Una sesión nueva se rechaza
	 * si ya hay {@link LimitesEntrenamiento#SESIONES_EN_LA_VENTANA_MAX} que empiezan cerca de ella.
	 */
	@Transactional
	public ResultadoDeAlta<EntrenamientoResponse> iniciar(UUID alumnoId, IniciarEntrenamientoRequest request) {
		exigirConsentimiento(alumnoId);
		validar(request);
		Instant iniciadoEn = fechaDelCliente(request.iniciadoEn(), "El inicio del entrenamiento");

		Optional<EntrenamientoRealizado> existente = entrenamientoRepository
				.findByIdAndAlumnoId(request.id(), alumnoId);
		if (existente.isPresent()) {
			return new ResultadoDeAlta<>(aResponse(existente.get()), false);
		}
		DiaRutina dia = diaRutinaRepository.findByIdAndVersionRutinaAlumnoId(request.diaRutinaId(), alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		// Tope blando: dos pedidos simultáneos pueden pasarlo por una sesión, que no cambia lo que acota.
		long cercanas = entrenamientoRepository.countByAlumnoIdAndIniciadoEnBetween(alumnoId,
				iniciadoEn.minus(LimitesEntrenamiento.VENTANA_DEL_TOPE), iniciadoEn.plus(LimitesEntrenamiento.VENTANA_DEL_TOPE));
		if (cercanas >= LimitesEntrenamiento.SESIONES_EN_LA_VENTANA_MAX) {
			throw new LimiteDeEntrenamientosException();
		}

		int insertadas = entrenamientoRepository.insertarSiNoExiste(request.id(), alumnoId,
				dia.getVersion().getId(), dia.getId(), iniciadoEn, ahora());
		// Sin filas insertadas, el id ya existía: si es del alumno lo ganó otro pedido igual y se devuelve esa
		// sesión; si no, es de otro alumno y se responde como inexistente.
		EntrenamientoRealizado entrenamiento = entrenamientoRepository.findByIdAndAlumnoId(request.id(), alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		return new ResultadoDeAlta<>(aResponse(entrenamiento), insertadas == 1);
	}

	/**
	 * Registra una serie en una sesión del alumno. Si el id de la serie ya existe en esa sesión la devuelve
	 * tal cual, aunque la sesión ya esté finalizada (un reintento no es una serie nueva). El lock de la fila
	 * de la sesión serializa este registro con otros y con finalizar.
	 */
	@Transactional
	public ResultadoDeAlta<SerieResponse> registrarSerie(UUID alumnoId, UUID entrenamientoId,
			RegistrarSerieRequest request) {
		exigirConsentimiento(alumnoId);
		validar(request);
		Instant realizadaEn = fechaDelCliente(request.realizadaEn(), "La fecha de la serie");

		EntrenamientoRealizado entrenamiento = entrenamientoParaEscribir(entrenamientoId, alumnoId);
		Optional<SerieRealizada> existente = serieRepository.findById(request.id());
		if (existente.isPresent()) {
			if (!entrenamientoId.equals(existente.get().getEntrenamiento().getId())) {
				throw new RecursoNoEncontradoException();
			}
			return new ResultadoDeAlta<>(aResponse(existente.get()), false);
		}
		if (entrenamiento.getEstado() == EstadoEntrenamiento.FINALIZADO) {
			throw new EntrenamientoFinalizadoException();
		}
		Ejercicio ejercicio = ejercicioRepository.findById(request.ejercicioId())
				.orElseThrow(() -> new ValidacionException("El ejercicio elegido no existe en el catálogo."));
		EjercicioRutina planificado = request.ejercicioRutinaId() == null ? null
				: ejercicioRutinaRepository.findByIdAndDiaId(request.ejercicioRutinaId(), entrenamiento.getDia().getId())
						.orElseThrow(() -> new ValidacionException(
								"El ejercicio planificado no es del día de este entrenamiento."));
		if (serieRepository.existsByEntrenamientoIdAndOrden(entrenamientoId, request.orden())) {
			throw new OrdenDeSerieRepetidoException();
		}

		SerieRealizada serie;
		try {
			serie = serieRepository.saveAndFlush(new SerieRealizada(request.id(), entrenamiento, ejercicio,
					planificado, request.orden(), request.pesoKg().setScale(ESCALA_PESO, RoundingMode.HALF_UP),
					request.repeticiones(), request.rir(), realizadaEn, ahora()));
		}
		catch (DataIntegrityViolationException e) {
			// El lock es por sesión y la PK es global: el mismo id puede llegar a la vez a otra sesión, y el
			// pedido que pierde ve una serie que no es de este entrenamiento, como el caso sin carrera de arriba.
			if (!CONSTRAINT_PK_SERIE.equals(constraintViolada(e))) {
				throw e;
			}
			throw new RecursoNoEncontradoException();
		}
		return new ResultadoDeAlta<>(aResponse(serie), true);
	}

	/**
	 * Finaliza la sesión. Es idempotente: si ya estaba finalizada devuelve la sesión sin cambiar su
	 * {@code finalizadoEn}.
	 */
	@Transactional
	public EntrenamientoResponse finalizar(UUID alumnoId, UUID entrenamientoId, FinalizarEntrenamientoRequest request) {
		exigirConsentimiento(alumnoId);
		if (request == null || request.finalizadoEn() == null) {
			throw new ValidacionException("Indicá cuándo terminó el entrenamiento.");
		}
		Instant finalizadoEn = fechaDelCliente(request.finalizadoEn(), "El fin del entrenamiento");

		EntrenamientoRealizado entrenamiento = entrenamientoParaEscribir(entrenamientoId, alumnoId);
		if (entrenamiento.getEstado() == EstadoEntrenamiento.FINALIZADO) {
			return aResponse(entrenamiento);
		}
		if (finalizadoEn.isBefore(entrenamiento.getIniciadoEn())) {
			throw new ValidacionException("El entrenamiento no puede terminar antes de haber empezado.");
		}
		entrenamiento.finalizar(finalizadoEn);
		EntrenamientoRealizado guardado = entrenamientoRepository.saveAndFlush(entrenamiento);
		eventoService.registrarEnInstante(alumnoId, TipoEvento.ENTRENAMIENTO_FINALIZADO, entrenamientoId, finalizadoEn);
		return aResponse(guardado);
	}

	/**
	 * Historial del alumno: sus entrenamientos de los últimos 90 días, del más reciente al más viejo, con las
	 * series de cada uno ordenadas. Las series se traen con una segunda consulta por los ids de la página.
	 */
	@Transactional(readOnly = true)
	public EntrenamientosPaginaResponse historial(UUID alumnoId, int pagina, int tamanio) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		Instant desde = clock.instant().minus(LimitesEntrenamiento.VENTANA_DEL_HISTORIAL);
		// El id desempata sesiones con el mismo inicio para que las páginas no repitan ni salteen filas.
		Sort orden = Sort.by(Sort.Direction.DESC, "iniciadoEn").and(Sort.by("id"));
		Page<EntrenamientoRealizado> resultado = entrenamientoRepository
				.findByAlumnoIdAndIniciadoEnGreaterThanEqual(alumnoId, desde, PageRequest.of(pagina, tamanio, orden));

		Map<UUID, List<SerieRealizada>> seriesPorEntrenamiento = resultado.isEmpty() ? Map.of()
				: serieRepository
						.findByEntrenamientoIdInOrderByOrden(
								resultado.getContent().stream().map(EntrenamientoRealizado::getId).toList())
						.stream().collect(Collectors.groupingBy(s -> s.getEntrenamiento().getId()));
		return new EntrenamientosPaginaResponse(
				resultado.getContent().stream()
						.map(e -> aResponse(e, seriesPorEntrenamiento.getOrDefault(e.getId(), List.of()))).toList(),
				resultado.getNumber(),
				resultado.getSize(),
				resultado.getTotalElements(),
				resultado.getTotalPages());
	}

	/** La sesión del alumno con lock de escritura; ajena o inexistente da 404 y un lock vencido da 409. */
	private EntrenamientoRealizado entrenamientoParaEscribir(UUID entrenamientoId, UUID alumnoId) {
		try {
			return entrenamientoRepository.buscarParaEscribir(entrenamientoId, alumnoId)
					.orElseThrow(RecursoNoEncontradoException::new);
		}
		catch (PessimisticLockingFailureException e) {
			throw new ConflictoDeConcurrenciaException();
		}
	}

	/**
	 * Un alumno dado de baja se trata como inexistente (D-41). Registrar un entrenamiento es recolectar datos de
	 * salud: sin consentimiento aceptado se rechaza con 409 antes de leer el pedido (RNF-27).
	 */
	private void exigirConsentimiento(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
		if (alumno.getConsentimientoEn() == null) {
			throw new ConsentimientoRequeridoException();
		}
	}

	/** Para leer: un alumno dado de baja se trata como inexistente; INVITADO, ACTIVO y PAUSADO leen su historial (D-41). */
	private void exigirAlumnoNoDadoDeBaja(UUID alumnoId) {
		alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	private Instant ahora() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}

	/**
	 * Una fecha que manda el cliente no puede estar en el futuro más allá de la tolerancia ni antes del piso
	 * fijo. Se trunca a microsegundos, la precisión de la base, para que la respuesta de la primera vez y la
	 * de un reintento sean idénticas.
	 */
	private Instant fechaDelCliente(Instant fecha, String cual) {
		if (fecha.isAfter(clock.instant().plus(LimitesEntrenamiento.TOLERANCIA_FUTURO))) {
			throw new ValidacionException(cual + " no puede estar en el futuro.");
		}
		if (fecha.isBefore(LimitesEntrenamiento.FECHA_MINIMA)) {
			throw new ValidacionException(cual + " no puede ser anterior a 2020.");
		}
		return fecha.truncatedTo(ChronoUnit.MICROS);
	}

	// ---- Reglas de negocio (RF-01) ----

	private static void validar(IniciarEntrenamientoRequest request) {
		if (request == null || request.id() == null || request.diaRutinaId() == null || request.iniciadoEn() == null) {
			throw new ValidacionException("Completá los datos del entrenamiento.");
		}
	}

	private static void validar(RegistrarSerieRequest request) {
		if (request == null || request.id() == null || request.ejercicioId() == null || request.realizadaEn() == null) {
			throw new ValidacionException("Completá los datos de la serie.");
		}
		enRango(request.orden(), LimitesEntrenamiento.ORDEN_MIN, LimitesEntrenamiento.ORDEN_MAX, "orden");
		enRango(request.repeticiones(), LimitesEntrenamiento.REPETICIONES_MIN, LimitesEntrenamiento.REPETICIONES_MAX,
				"repeticiones");
		BigDecimal peso = request.pesoKg();
		if (peso == null || peso.signum() < 0 || peso.compareTo(new BigDecimal(LimitesEntrenamiento.PESO_KG_MAX)) > 0) {
			throw new ValidacionException("El peso tiene que estar entre 0 y " + LimitesEntrenamiento.PESO_KG_MAX
					+ " kg.");
		}
		// El RIR es opcional; solo se valida el rango, aunque el ejercicio planificado no lo pida.
		Integer rir = request.rir();
		if (rir != null && (rir < LimitesEntrenamiento.RIR_MIN || rir > LimitesEntrenamiento.RIR_MAX)) {
			throw new ValidacionException("El RIR tiene que estar entre " + LimitesEntrenamiento.RIR_MIN + " y "
					+ LimitesEntrenamiento.RIR_MAX + ".");
		}
	}

	private static void enRango(Integer valor, int min, int max, String campo) {
		if (valor == null || valor < min || valor > max) {
			throw new ValidacionException("El valor de " + campo + " tiene que estar entre " + min + " y " + max + ".");
		}
	}

	// ---- Mapeo a DTO ----

	private EntrenamientoResponse aResponse(EntrenamientoRealizado entrenamiento) {
		return aResponse(entrenamiento, serieRepository.findByEntrenamientoIdOrderByOrden(entrenamiento.getId()));
	}

	private static EntrenamientoResponse aResponse(EntrenamientoRealizado e, List<SerieRealizada> series) {
		return new EntrenamientoResponse(e.getId(), e.getDia().getId(), e.getVersion().getNumero(), e.getEstado(),
				e.getIniciadoEn(), e.getFinalizadoEn(), series.stream().map(EntrenamientoService::aResponse).toList());
	}

	private static String constraintViolada(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve ? cve.getConstraintName() : null;
	}

	private static SerieResponse aResponse(SerieRealizada s) {
		EjercicioRutina planificado = s.getEjercicioRutina();
		return new SerieResponse(s.getId(), s.getEjercicio().getId(), planificado == null ? null : planificado.getId(),
				s.getOrden(), s.getPesoKg(), s.getRepeticiones(), s.getRir(), s.getRealizadaEn());
	}
}
