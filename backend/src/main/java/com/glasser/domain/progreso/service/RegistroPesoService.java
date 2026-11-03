package com.glasser.domain.progreso.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.dto.LimitesEntrenamiento;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.LimitesProgreso;
import com.glasser.domain.progreso.dto.RegistroPesoRequest;
import com.glasser.domain.progreso.dto.RegistroPesoResponse;
import com.glasser.domain.progreso.entity.RegistroPeso;
import com.glasser.domain.progreso.repository.RegistroPesoRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Peso corporal del propio alumno (RF-05). El {@code alumnoId} sale siempre del token. Un peso por alumno y
 * fecha: guardar de nuevo el mismo día reemplaza el valor. El coach puede leer el peso de sus alumnos.
 */
@Service
public class RegistroPesoService {

	/** Nombre que PostgreSQL le da a la PK de {@code registro_peso} (V10 no la nombra). */
	private static final String CONSTRAINT_PK = "registro_peso_pkey";

	private final AlumnoRepository alumnoRepository;
	private final RegistroPesoRepository pesoRepository;
	private final EventoActividadService eventoService;
	private final Clock clock;

	public RegistroPesoService(AlumnoRepository alumnoRepository, RegistroPesoRepository pesoRepository,
			EventoActividadService eventoService, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.pesoRepository = pesoRepository;
		this.eventoService = eventoService;
		this.clock = clock;
	}

	/**
	 * Guarda el peso de una fecha. Responde "creado" si el alumno no tenía peso ese día y "existente" si lo
	 * reemplazó o repitió (la última escritura gana). El {@code id} del request tiene que ser nuevo o el del
	 * peso de esa misma fecha; de otro alumno responde como inexistente (D-10) y de otra fecha, 400.
	 */
	@Transactional
	public ResultadoDeAlta<RegistroPesoResponse> guardar(UUID alumnoId, LocalDate fecha, RegistroPesoRequest request) {
		exigirConsentimiento(alumnoId);
		BigDecimal kg = validar(request);
		validarFechaDeEscritura(fecha);

		RegistroPeso conEseId = pesoRepository.findById(request.id()).orElse(null);
		if (conEseId != null) {
			if (!alumnoId.equals(conEseId.getAlumno().getId())) {
				throw new RecursoNoEncontradoException();
			}
			if (!fecha.equals(conEseId.getFecha())) {
				throw new ValidacionException("Ese registro de peso es de otra fecha.");
			}
		}
		boolean creado = !pesoRepository.existsByAlumnoIdAndFecha(alumnoId, fecha);
		try {
			pesoRepository.guardar(request.id(), alumnoId, fecha, kg, ahora());
		}
		catch (DataIntegrityViolationException e) {
			// Otro pedido tomó el mismo id en este instante para otro alumno u otra fecha: como el caso sin carrera.
			if (!CONSTRAINT_PK.equals(constraintViolada(e))) {
				throw e;
			}
			throw new RecursoNoEncontradoException();
		}
		if (creado) {
			// Reemplazar el peso del mismo día no suma otro evento (D-156).
			eventoService.registrarEnFecha(alumnoId, TipoEvento.PESO_REGISTRADO, request.id(), fecha);
		}
		return new ResultadoDeAlta<>(new RegistroPesoResponse(request.id(), fecha, kg), creado);
	}

	/** Pesos del propio alumno en el rango, del más viejo al más nuevo (por defecto, los últimos 90 días). */
	@Transactional(readOnly = true)
	public List<RegistroPesoResponse> listar(UUID alumnoId, LocalDate desde, LocalDate hasta) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		return listarPesos(alumnoId, desde, hasta);
	}

	/** Lo mismo para el coach, que solo ve a sus alumnos: uno ajeno o inexistente responde 404. */
	@Transactional(readOnly = true)
	public List<RegistroPesoResponse> listarParaCoach(UUID coachId, UUID alumnoId, LocalDate desde, LocalDate hasta) {
		alumnoRepository.findByIdAndCoachId(alumnoId, coachId).orElseThrow(RecursoNoEncontradoException::new);
		return listarPesos(alumnoId, desde, hasta);
	}

	/** Borra el peso de una fecha (RNF-29). Sin peso ese día, o de otro alumno, responde 404. */
	@Transactional
	public void borrar(UUID alumnoId, LocalDate fecha) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		if (pesoRepository.borrar(alumnoId, fecha) == 0) {
			throw new RecursoNoEncontradoException();
		}
	}

	private List<RegistroPesoResponse> listarPesos(UUID alumnoId, LocalDate desde, LocalDate hasta) {
		LocalDate fin = hasta != null ? hasta : hoy();
		LocalDate inicio = desde != null ? desde : fin.minusDays(LimitesProgreso.PESO_VENTANA_POR_DEFECTO.toDays());
		if (inicio.isAfter(fin)) {
			throw new ValidacionException("La fecha desde no puede ser posterior a la fecha hasta.");
		}
		if (ChronoUnit.DAYS.between(inicio, fin) > LimitesProgreso.PESO_RANGO_MAX_DIAS) {
			throw new ValidacionException("El rango no puede pasar de " + LimitesProgreso.PESO_RANGO_MAX_DIAS + " días.");
		}
		return pesoRepository.findByAlumnoIdAndFechaBetweenOrderByFecha(alumnoId, inicio, fin).stream()
				.map(p -> new RegistroPesoResponse(p.getId(), p.getFecha(), p.getKg())).toList();
	}

	// ---- Reglas de negocio ----

	/** Devuelve el peso normalizado a 1 decimal. */
	private static BigDecimal validar(RegistroPesoRequest request) {
		if (request == null || request.id() == null || request.kg() == null) {
			throw new ValidacionException("Completá el peso.");
		}
		BigDecimal kg = request.kg();
		if (kg.compareTo(new BigDecimal(LimitesProgreso.KG_MIN)) < 0
				|| kg.compareTo(new BigDecimal(LimitesProgreso.KG_MAX)) > 0) {
			throw new ValidacionException("El peso tiene que estar entre " + LimitesProgreso.KG_MIN + " y "
					+ LimitesProgreso.KG_MAX + " kg.");
		}
		// 72 y 72.50 valen; 72.55 no: el peso se guarda con 1 decimal y no se redondea en silencio.
		if (kg.stripTrailingZeros().scale() > LimitesProgreso.KG_DECIMALES_MAX) {
			throw new ValidacionException("El peso admite un solo decimal, por ejemplo 72,5.");
		}
		return kg.setScale(LimitesProgreso.KG_DECIMALES_MAX);
	}

	/**
	 * No futura (hoy en UTC, con la tolerancia de reloj de entrenamiento) y hasta 7 días atrás. Un dispositivo
	 * al este de UTC puede tener ya el día siguiente: ese caso se rechaza, igual que una fecha adelantada.
	 */
	private void validarFechaDeEscritura(LocalDate fecha) {
		if (fecha == null) {
			throw new ValidacionException("Indicá la fecha del peso.");
		}
		LocalDate maxima = LocalDate.ofInstant(clock.instant().plus(LimitesEntrenamiento.TOLERANCIA_FUTURO), ZoneOffset.UTC);
		if (fecha.isAfter(maxima)) {
			throw new ValidacionException("La fecha del peso no puede estar en el futuro.");
		}
		if (fecha.isBefore(hoy().minusDays(LimitesProgreso.PESO_DIAS_HACIA_ATRAS_MAX))) {
			throw new ValidacionException("Solo podés cargar el peso de hasta "
					+ LimitesProgreso.PESO_DIAS_HACIA_ATRAS_MAX + " días atrás.");
		}
	}

	/**
	 * Un alumno dado de baja se trata como inexistente; sin consentimiento no se guardan datos de salud (RNF-27).
	 * Toma el lock de escritura del alumno, como el registro de comidas: serializa sus guardados de peso para que
	 * "creado" y el evento salgan de lo que de verdad pasó, y un lock vencido responde 409.
	 */
	private void exigirConsentimiento(UUID alumnoId) {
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

	private void exigirAlumnoNoDadoDeBaja(UUID alumnoId) {
		alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	private LocalDate hoy() {
		return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
	}

	private Instant ahora() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}

	private static String constraintViolada(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve ? cve.getConstraintName() : null;
	}
}
