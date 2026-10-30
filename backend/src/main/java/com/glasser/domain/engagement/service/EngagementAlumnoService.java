package com.glasser.domain.engagement.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.dto.RachaResponse;
import com.glasser.domain.engagement.dto.ZonaHorariaRequest;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Racha y zona horaria del propio alumno. El {@code alumnoId} sale siempre del token. La racha se deriva de los
 * eventos de actividad (D-125) y el día de hoy y el lunes de la semana se cortan con la zona del alumno, no con UTC.
 */
@Service
public class EngagementAlumnoService {

	private static final List<TipoEvento> TIPOS_QUE_CUENTAN = Arrays.stream(TipoEvento.values())
			.filter(TipoEvento::cuentaParaRacha).toList();

	private final AlumnoRepository alumnoRepository;
	private final EventoActividadRepository eventoRepository;
	private final Clock clock;

	public EngagementAlumnoService(AlumnoRepository alumnoRepository, EventoActividadRepository eventoRepository,
			Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.eventoRepository = eventoRepository;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public RachaResponse racha(UUID alumnoId) {
		Alumno alumno = alumnoNoDadoDeBaja(alumnoId);
		LocalDate hoy = LocalDate.now(clock.withZone(ZoneId.of(alumno.getZonaHoraria())));
		List<LocalDate> dias = eventoRepository.fechasConActividad(alumnoId, TIPOS_QUE_CUENTAN, hoy);
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(dias, hoy);
		LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		int diasDeLaSemana = (int) dias.stream().filter(d -> !d.isBefore(lunes)).count();
		return new RachaResponse(racha.actual(), racha.maxima(), racha.ultimaActividad(), racha.enRiesgoHoy(),
				diasDeLaSemana);
	}

	/** Cambia la zona hacia adelante: los eventos ya guardados conservan su día local. */
	@Transactional
	public void cambiarZona(UUID alumnoId, ZonaHorariaRequest request) {
		Alumno alumno = alumnoNoDadoDeBaja(alumnoId);
		String zona = request == null || request.zona() == null ? "" : request.zona().trim();
		if (!ZoneId.getAvailableZoneIds().contains(zona)) {
			throw new ValidacionException("La zona horaria no es válida. Usá una zona como America/Argentina/Buenos_Aires.");
		}
		alumno.cambiarZonaHoraria(zona);
	}

	private Alumno alumnoNoDadoDeBaja(UUID alumnoId) {
		return alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
	}
}
