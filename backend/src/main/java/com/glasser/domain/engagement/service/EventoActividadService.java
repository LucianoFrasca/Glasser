package com.glasser.domain.engagement.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emite los eventos de actividad del alumno. Lo llaman los servicios de entrenamiento, comida y peso dentro de su
 * propia transacción, así el evento y el registro de origen se confirman o se deshacen juntos. El día local se
 * calcula una sola vez, al emitir, con la zona que el alumno tiene en ese momento.
 */
@Service
public class EventoActividadService {

	private final AlumnoRepository alumnoRepository;
	private final EventoActividadRepository eventoRepository;
	private final Clock clock;

	public EventoActividadService(AlumnoRepository alumnoRepository, EventoActividadRepository eventoRepository,
			Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.eventoRepository = eventoRepository;
		this.clock = clock;
	}

	/** Emite un evento que ocurrió en un instante conocido (por ejemplo el fin de un entrenamiento). */
	@Transactional(propagation = Propagation.MANDATORY)
	public void registrarEnInstante(UUID alumnoId, TipoEvento tipo, UUID referenciaId, Instant ocurridoEn) {
		ZoneId zona = zonaDe(alumnoId);
		insertar(alumnoId, tipo, referenciaId, ocurridoEn, LocalDate.ofInstant(ocurridoEn, zona));
	}

	/**
	 * Emite un evento de un día que informa el dispositivo (la fecha de la comida o del peso): ese día manda aunque
	 * la sincronización llegue después. {@code ocurrido_en} es el reloj del servidor.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void registrarEnFecha(UUID alumnoId, TipoEvento tipo, UUID referenciaId, LocalDate fechaLocal) {
		insertar(alumnoId, tipo, referenciaId, clock.instant(), fechaLocal);
	}

	private void insertar(UUID alumnoId, TipoEvento tipo, UUID referenciaId, Instant ocurridoEn, LocalDate fechaLocal) {
		eventoRepository.insertarSiNoExiste(UUID.randomUUID(), alumnoId, tipo.name(), referenciaId,
				ocurridoEn.truncatedTo(ChronoUnit.MICROS), fechaLocal);
	}

	private ZoneId zonaDe(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).orElseThrow(RecursoNoEncontradoException::new);
		return ZoneId.of(alumno.getZonaHoraria());
	}
}
