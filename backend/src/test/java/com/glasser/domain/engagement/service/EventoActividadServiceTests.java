package com.glasser.domain.engagement.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventoActividadServiceTests {

	/** 03:30 UTC del 1/7: en Buenos Aires (UTC-3) ya es 1/7 00:30 y en Santiago (UTC-4) sigue siendo 30/6 23:30. */
	private static final Instant MEDIANOCHE = Instant.parse("2026-07-01T03:30:00Z");

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private EventoActividadRepository eventoRepository;

	private final Clock clock = Clock.fixed(MEDIANOCHE, ZoneOffset.UTC);
	private EventoActividadService service;
	private Alumno alumno;

	@BeforeEach
	void setUp() {
		service = new EventoActividadService(alumnoRepository, eventoRepository, clock);
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", MEDIANOCHE);
		ReflectionTestUtils.setField(usuarioCoach, "id", UUID.randomUUID());
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", MEDIANOCHE);
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		alumno = new Alumno(usuario, new Coach(usuarioCoach), MEDIANOCHE);
		ReflectionTestUtils.setField(alumno, "id", UUID.randomUUID());
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
	}

	@Test
	void unEntrenamientoALasTresYMediaUtcEsDelPrimeroDeJulioParaBuenosAires() {
		UUID origen = UUID.randomUUID();

		service.registrarEnInstante(alumno.getId(), TipoEvento.ENTRENAMIENTO_FINALIZADO, origen, MEDIANOCHE);

		verify(eventoRepository).insertarSiNoExiste(any(), eq(alumno.getId()), eq("ENTRENAMIENTO_FINALIZADO"), eq(origen),
				eq(MEDIANOCHE), eq(LocalDate.of(2026, 7, 1)));
	}

	@Test
	void elMismoInstanteEsDelTreintaDeJunioParaSantiago() {
		alumno.cambiarZonaHoraria("America/Santiago");
		UUID origen = UUID.randomUUID();

		service.registrarEnInstante(alumno.getId(), TipoEvento.ENTRENAMIENTO_FINALIZADO, origen, MEDIANOCHE);

		verify(eventoRepository).insertarSiNoExiste(any(), eq(alumno.getId()), eq("ENTRENAMIENTO_FINALIZADO"), eq(origen),
				eq(MEDIANOCHE), eq(LocalDate.of(2026, 6, 30)));
	}

	@Test
	void unaComidaConFechaDelDispositivoConservaEsaFechaAunqueLaSincronizacionLlegueDespues() {
		UUID origen = UUID.randomUUID();
		LocalDate fechaDeLaComida = LocalDate.of(2026, 6, 28);

		service.registrarEnFecha(alumno.getId(), TipoEvento.COMIDA_REGISTRADA, origen, fechaDeLaComida);

		verify(eventoRepository).insertarSiNoExiste(any(), eq(alumno.getId()), eq("COMIDA_REGISTRADA"), eq(origen),
				eq(MEDIANOCHE), eq(fechaDeLaComida));
	}
}
