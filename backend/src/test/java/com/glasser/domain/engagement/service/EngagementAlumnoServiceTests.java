package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.engagement.dto.RachaResponse;
import com.glasser.domain.engagement.dto.ZonaHorariaRequest;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EngagementAlumnoServiceTests {

	private static final LocalDate JUEVES = LocalDate.of(2026, 7, 2);
	private static final LocalDate MIERCOLES = JUEVES.minusDays(1);

	/** Jueves 2026-07-02 03:30 UTC: en Buenos Aires (UTC-3) ya es jueves 00:30 y en Santiago (UTC-4) sigue siendo miércoles 23:30. */
	private final Clock clock = Clock.fixed(Instant.parse("2026-07-02T03:30:00Z"), ZoneOffset.UTC);

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private EventoActividadRepository eventoRepository;

	private EngagementAlumnoService service;
	private Alumno alumno;
	private Alumno otroAlumno;

	@BeforeEach
	void setUp() {
		service = new EngagementAlumnoService(alumnoRepository, eventoRepository, clock);
		alumno = alumno();
		otroAlumno = alumno();
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(otroAlumno.getId())).thenReturn(Optional.of(otroAlumno));
	}

	private Alumno alumno() {
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuarioCoach, "id", UUID.randomUUID());
		Coach coach = new Coach(usuarioCoach);
		ReflectionTestUtils.setField(coach, "id", UUID.randomUUID());
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Alumno nuevo = new Alumno(usuario, coach, clock.instant());
		ReflectionTestUtils.setField(nuevo, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(nuevo, "estado", EstadoAlumno.ACTIVO);
		return nuevo;
	}

	private void conDias(Alumno de, LocalDate... dias) {
		when(eventoRepository.fechasConActividad(eq(de.getId()), anyCollection(), any())).thenReturn(List.of(dias));
	}

	// ---- racha: borde de medianoche con dos zonas ----

	@Test
	void conActividadElMiercolesElAlumnoDeBuenosAiresYaEstaEnRiesgoPorqueSuHoyEsJueves() {
		conDias(alumno, MIERCOLES);

		RachaResponse racha = service.racha(alumno.getId());

		assertThat(racha.rachaActual()).isEqualTo(1);
		assertThat(racha.ultimaActividad()).isEqualTo(MIERCOLES);
		assertThat(racha.enRiesgoHoy()).isTrue();
	}

	@Test
	void conLaMismaActividadElAlumnoDeSantiagoNoEstaEnRiesgoPorqueSuHoyTodaviaEsMiercoles() {
		alumno.cambiarZonaHoraria("America/Santiago");
		conDias(alumno, MIERCOLES);

		RachaResponse racha = service.racha(alumno.getId());

		assertThat(racha.rachaActual()).isEqualTo(1);
		assertThat(racha.enRiesgoHoy()).isFalse();
	}

	@Test
	void laRachaSeConsultaHastaElHoyDeLaZonaDelAlumnoYSoloConLosTiposQueCuentan() {
		alumno.cambiarZonaHoraria("America/Santiago");
		conDias(alumno);

		service.racha(alumno.getId());

		verify(eventoRepository).fechasConActividad(alumno.getId(),
				List.of(TipoEvento.ENTRENAMIENTO_FINALIZADO, TipoEvento.COMIDA_REGISTRADA), MIERCOLES);
	}

	@Test
	void laSemanaEmpiezaElLunesEnLaZonaDelAlumno() {
		LocalDate lunes = LocalDate.of(2026, 6, 29);
		// Santiago: hoy es miércoles 1/7 y la semana empezó el lunes 29/6; el domingo 28/6 queda afuera.
		alumno.cambiarZonaHoraria("America/Santiago");
		conDias(alumno, lunes.minusDays(1), lunes, MIERCOLES);

		assertThat(service.racha(alumno.getId()).diasActivosEstaSemana()).isEqualTo(2);
	}

	@Test
	void sinActividadTodoEstaEnCeroYSinUltimoDia() {
		conDias(alumno);

		assertThat(service.racha(alumno.getId())).isEqualTo(new RachaResponse(0, 0, null, false, 0));
	}

	@Test
	void laRachaMaximaSobreviveAlCorteDeLaRachaActual() {
		conDias(alumno, JUEVES.minusDays(12), JUEVES.minusDays(11), JUEVES.minusDays(10), JUEVES.minusDays(9));

		RachaResponse racha = service.racha(alumno.getId());

		assertThat(racha.rachaActual()).isZero();
		assertThat(racha.rachaMaxima()).isEqualTo(4);
	}

	// ---- aislamiento ----

	@Test
	void laRachaSeLeeSoloConElIdDelTokenYNoMezclaAlumnos() {
		conDias(alumno, JUEVES);
		conDias(otroAlumno);

		assertThat(service.racha(alumno.getId()).rachaActual()).isEqualTo(1);
		assertThat(service.racha(otroAlumno.getId()).rachaActual()).isZero();
	}

	@Test
	void unAlumnoInexistenteODadoDeBajaResponde404() {
		ReflectionTestUtils.setField(otroAlumno, "estado", EstadoAlumno.BAJA);

		assertThatThrownBy(() -> service.racha(otroAlumno.getId())).isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.racha(UUID.randomUUID())).isInstanceOf(RecursoNoEncontradoException.class);
	}

	// ---- zona horaria ----

	@Test
	void cambiarLaZonaLaGuardaEnElAlumnoDelTokenYNoEnOtro() {
		service.cambiarZona(alumno.getId(), new ZonaHorariaRequest("America/Santiago"));

		assertThat(alumno.getZonaHoraria()).isEqualTo("America/Santiago");
		assertThat(otroAlumno.getZonaHoraria()).isEqualTo(Alumno.ZONA_POR_DEFECTO);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   ", "Marte/Olympus", "america/santiago", "UTC+3" })
	void unaZonaVaciaOInvalidaSeRechazaYNoCambiaNada(String zona) {
		assertThatThrownBy(() -> service.cambiarZona(alumno.getId(), new ZonaHorariaRequest(zona)))
				.isInstanceOf(ValidacionException.class);

		assertThat(alumno.getZonaHoraria()).isEqualTo(Alumno.ZONA_POR_DEFECTO);
	}

	@Test
	void cambiarLaZonaDeUnAlumnoInexistenteResponde404() {
		assertThatThrownBy(() -> service.cambiarZona(UUID.randomUUID(), new ZonaHorariaRequest("America/Santiago")))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}
}
