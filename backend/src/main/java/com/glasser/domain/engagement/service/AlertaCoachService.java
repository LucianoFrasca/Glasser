package com.glasser.domain.engagement.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.dto.AlertaResponse;
import com.glasser.domain.engagement.repository.AlertaInactividadRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alertas de un alumno vistas por su coach. El {@code coachId} sale siempre del token: un alumno o una alerta de otro
 * coach, o una alerta que no es de ese alumno, responden lo mismo que una inexistente.
 */
@Service
public class AlertaCoachService {

	/** Cuántas alertas devuelve el listado: alcanza para más de seis meses de un alumno inactivo. */
	static final int MAXIMO_DEL_LISTADO = 100;

	private final AlumnoRepository alumnoRepository;
	private final AlertaInactividadRepository alertaRepository;
	private final Clock clock;

	public AlertaCoachService(AlumnoRepository alumnoRepository, AlertaInactividadRepository alertaRepository,
			Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.alertaRepository = alertaRepository;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<AlertaResponse> listar(UUID coachId, UUID alumnoId) {
		alumnoRepository.findByIdAndCoachId(alumnoId, coachId).orElseThrow(RecursoNoEncontradoException::new);
		return alertaRepository
				.findByAlumnoIdOrderBySemanaInicioDescCreadaEnDescTipoAsc(alumnoId, Limit.of(MAXIMO_DEL_LISTADO))
				.stream().map(AlertaResponse::de).toList();
	}

	/** Idempotente: marcar vista una alerta ya vista devuelve la misma alerta sin cambiar cuándo se vio. */
	@Transactional
	public AlertaResponse marcarVista(UUID coachId, UUID alumnoId, UUID alertaId) {
		alertaRepository.findByIdAndAlumnoIdAndAlumnoCoachId(alertaId, alumnoId, coachId)
				.orElseThrow(RecursoNoEncontradoException::new);
		// A microsegundos, la precisión de la base: la respuesta tiene que coincidir con lo que se lee después.
		// El UPDATE condicional solo cambia una alerta ABIERTA: si otro pedido ya la vio, no pisa su vista_en.
		alertaRepository.marcarVistaSiAbierta(alertaId, clock.instant().truncatedTo(ChronoUnit.MICROS));
		return AlertaResponse.de(alertaRepository.findById(alertaId).orElseThrow(RecursoNoEncontradoException::new));
	}
}
