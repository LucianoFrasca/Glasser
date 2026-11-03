package com.glasser.domain.engagement.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.dto.ResumenSemanalResponse;
import com.glasser.domain.engagement.entity.ResumenSemanal;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.domain.engagement.repository.ResumenSemanalRepository;
import com.glasser.domain.engagement.repository.ResumenSemanalRepository.TotalesDeEntrenamiento;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository.ComidasDelDia;
import com.glasser.domain.progreso.entity.RegistroPeso;
import com.glasser.domain.progreso.repository.RegistroPesoRepository;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resumen semanal de una semana cerrada (D-163). El alumno lee el suyo con el {@code alumnoId} del token; el coach lee
 * el de un alumno suyo con el {@code coachId} del token y el {@code alumnoId} de la URL, y uno ajeno responde igual que
 * uno inexistente. La semana se calcula en cada lectura hasta 2 días
 * completos después del cierre; desde el miércoles se guarda y las lecturas siguientes la devuelven sin recalcular.
 * La variación de peso nunca se guarda.
 */
@Service
public class ResumenSemanalService {

	private final AlumnoRepository alumnoRepository;
	private final EventoActividadRepository eventoRepository;
	private final ComidaPlanificadaRepository comidaRepository;
	private final RegistroPesoRepository pesoRepository;
	private final ResumenSemanalRepository resumenRepository;
	private final Clock clock;

	public ResumenSemanalService(AlumnoRepository alumnoRepository, EventoActividadRepository eventoRepository,
			ComidaPlanificadaRepository comidaRepository, RegistroPesoRepository pesoRepository,
			ResumenSemanalRepository resumenRepository, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.eventoRepository = eventoRepository;
		this.comidaRepository = comidaRepository;
		this.pesoRepository = pesoRepository;
		this.resumenRepository = resumenRepository;
		this.clock = clock;
	}

	/**
	 * Resumen del propio alumno. El peso es un dato de salud: sin consentimiento no se lee (RNF-27), igual que en la 13a.
	 *
	 * @param semana lunes pedido (AAAA-MM-DD) o null para la última semana cerrada
	 * @return vacío si esa semana no tiene resumen (en curso, futura, anterior al consentimiento o de hace más de 12
	 *         semanas)
	 */
	@Transactional
	public Optional<ResumenSemanalResponse> delAlumno(UUID alumnoId, String semana) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
		if (alumno.getConsentimientoEn() == null) {
			throw new ConsentimientoRequeridoException();
		}
		return resumir(alumno, semana);
	}

	/** Resumen de un alumno del coach: ACTIVO y con consentimiento, como en el tablero. Cualquier otro caso es 404. */
	@Transactional
	public Optional<ResumenSemanalResponse> delCoach(UUID coachId, UUID alumnoId, String semana) {
		Alumno alumno = alumnoRepository.findActivoConConsentimientoDelCoach(alumnoId, coachId)
				.orElseThrow(RecursoNoEncontradoException::new);
		return resumir(alumno, semana);
	}

	private Optional<ResumenSemanalResponse> resumir(Alumno alumno, String semana) {
		ZoneId zona = ZoneId.of(alumno.getZonaHoraria());
		LocalDate hoy = LocalDate.now(clock.withZone(zona));
		LocalDate lunes = semana == null ? ReglasDeResumenSemanal.ultimaSemanaCerrada(hoy) : lunesPedido(semana);
		if (!ReglasDeResumenSemanal.hayResumen(lunes, hoy, LocalDate.ofInstant(alumno.getConsentimientoEn(), zona))) {
			return Optional.empty();
		}
		Foto foto = resumenRepository.findByAlumnoIdAndSemanaInicio(alumno.getId(), lunes).map(Foto::de)
				.orElseGet(() -> calcular(alumno.getId(), lunes, hoy));
		return Optional.of(new ResumenSemanalResponse(lunes, lunes.plusDays(6), foto.entrenamientos(), foto.series(),
				foto.volumenKg(), foto.comidasRegistradas(), foto.comidasAsignadas(),
				Adherencia.calcular(foto.comidasRegistradas(), foto.comidasAsignadas()), foto.rachaAlCierre(),
				variacionDePeso(alumno.getId(), lunes, lunes.plusDays(6)), foto.calculadoEn()));
	}

	private static LocalDate lunesPedido(String semana) {
		LocalDate lunes;
		try {
			lunes = LocalDate.parse(semana);
		}
		catch (DateTimeParseException e) {
			throw new ValidacionException("La semana tiene que tener el formato AAAA-MM-DD, por ejemplo 2026-10-26.");
		}
		if (lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new ValidacionException("La semana tiene que ser el lunes en que empieza.");
		}
		return lunes;
	}

	/** Lo que se guarda de la semana, sin el peso (D-163): se lee de la fila o se calcula en el momento. */
	private record Foto(int entrenamientos, int series, BigDecimal volumenKg, int comidasRegistradas,
			int comidasAsignadas, int rachaAlCierre, Instant calculadoEn) {

		static Foto de(ResumenSemanal resumen) {
			return new Foto(resumen.getEntrenamientos(), resumen.getSeries(), resumen.getVolumenKg(),
					resumen.getComidasRegistradas(), resumen.getComidasAsignadas(), resumen.getRachaAlCierre(),
					resumen.getCalculadoEn());
		}
	}

	/**
	 * Calcula la semana con lo registrado hasta ahora. Hasta 2 días completos después del cierre la devuelve sin
	 * guardar, así lo que el alumno registró sin conexión y sincroniza el lunes o el martes entra en la próxima lectura.
	 * Desde el miércoles la guarda con INSERT ... ON CONFLICT DO NOTHING y devuelve la fila ganadora, que con dos
	 * lecturas simultáneas es la misma para las dos; de ahí en adelante no se recalcula (D-163).
	 */
	private Foto calcular(UUID alumnoId, LocalDate lunes, LocalDate hoy) {
		LocalDate domingo = lunes.plusDays(6);
		TotalesDeEntrenamiento entrenamiento = resumenRepository.totalesDeEntrenamiento(alumnoId, lunes, domingo);
		long comidasRegistradas = eventoRepository.countByAlumnoIdAndTipoAndFechaLocalBetween(alumnoId,
				TipoEvento.COMIDA_REGISTRADA, lunes, domingo);
		long comidasAsignadas = comidaRepository.contarPorDiaDelPlanVigente(List.of(alumnoId)).stream()
				.mapToLong(ComidasDelDia::cantidad).sum();
		List<LocalDate> diasConActividad = eventoRepository.fechasConActividad(alumnoId,
				EngagementAlumnoService.TIPOS_QUE_CUENTAN, domingo);
		int racha = CalculadoraDeRacha.calcular(diasConActividad, domingo).actual();
		Instant calculadoEn = clock.instant().truncatedTo(ChronoUnit.MICROS);
		Foto foto = new Foto((int) entrenamiento.getEntrenamientos(), (int) entrenamiento.getSeries(),
				entrenamiento.getVolumenKg(), (int) comidasRegistradas, (int) comidasAsignadas, racha, calculadoEn);
		if (!ReglasDeResumenSemanal.sePuedeGuardar(lunes, hoy)) {
			return foto;
		}
		resumenRepository.insertarSiNoExiste(UUID.randomUUID(), alumnoId, lunes, foto.entrenamientos(), foto.series(),
				foto.volumenKg(), foto.comidasRegistradas(), foto.comidasAsignadas(), foto.rachaAlCierre(),
				calculadoEn);
		return resumenRepository.findByAlumnoIdAndSemanaInicio(alumnoId, lunes).map(Foto::de)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	/**
	 * Último peso de la semana menos el último anterior a ella; null si falta alguno de los dos. Se calcula en cada
	 * lectura y no se guarda: es un dato de salud y si el alumno borra un peso tiene que dejar de verse (RNF-29).
	 */
	private BigDecimal variacionDePeso(UUID alumnoId, LocalDate lunes, LocalDate domingo) {
		Optional<RegistroPeso> deLaSemana = pesoRepository.findFirstByAlumnoIdAndFechaBetweenOrderByFechaDesc(alumnoId,
				lunes, domingo);
		if (deLaSemana.isEmpty()) {
			return null;
		}
		return pesoRepository.findFirstByAlumnoIdAndFechaLessThanOrderByFechaDesc(alumnoId, lunes)
				.map(previo -> deLaSemana.get().getKg().subtract(previo.getKg())).orElse(null);
	}
}
