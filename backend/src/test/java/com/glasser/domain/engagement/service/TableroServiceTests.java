package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.engagement.dto.AlumnoTableroResponse;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.AlertaInactividadRepository;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.domain.engagement.repository.EventoActividadRepository.ActividadDelDia;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository.ComidasDelDia;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TableroServiceTests {

	/** Viernes 2026-10-30 15:00 UTC: viernes 12:00 en Buenos Aires. La semana empezó el lunes 2026-10-26. */
	private static final LocalDate HOY = LocalDate.of(2026, 10, 30);
	private static final LocalDate LUNES = LocalDate.of(2026, 10, 26);

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC);
	private final UUID coachA = UUID.randomUUID();
	private final UUID coachB = UUID.randomUUID();

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private EventoActividadRepository eventoRepository;
	@Mock
	private ComidaPlanificadaRepository comidaRepository;
	@Mock
	private AlertaInactividadRepository alertaRepository;

	private TableroService service;

	@BeforeEach
	void setUp() {
		service = new TableroService(alumnoRepository, eventoRepository, comidaRepository, alertaRepository, clock);
	}

	private Alumno alumno(String nombre) {
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		Coach coach = new Coach(usuarioCoach);
		Usuario usuario = new Usuario(nombre + "@ejemplo.com", "hash", Rol.ALUMNO, nombre, clock.instant());
		Alumno alumno = new Alumno(usuario, coach, clock.instant().minusSeconds(30L * 86_400));
		ReflectionTestUtils.setField(alumno, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
		ReflectionTestUtils.setField(alumno, "consentimientoEn", clock.instant().minusSeconds(30L * 86_400));
		return alumno;
	}

	private void conAlumnos(UUID coach, Alumno... alumnos) {
		when(alumnoRepository.findActivosConConsentimientoDelCoach(coach)).thenReturn(List.of(alumnos));
	}

	private void conActividad(ActividadDelDia... filas) {
		when(eventoRepository.resumenPorDia(anyCollection(), anyCollection(), any(LocalDate.class))).thenReturn(List.of(filas));
	}

	private static ActividadDelDia dia(Alumno alumno, TipoEvento tipo, LocalDate fecha, long cantidad) {
		return new ActividadDelDia(alumno.getId(), tipo, fecha, cantidad);
	}

	@Test
	void armaLaFilaConEntrenamientosAdherenciaRachaYUltimaActividad() {
		Alumno juan = alumno("Juan");
		conAlumnos(coachA, juan);
		conActividad(dia(juan, TipoEvento.ENTRENAMIENTO_FINALIZADO, LUNES, 1),
				dia(juan, TipoEvento.ENTRENAMIENTO_FINALIZADO, HOY, 1),
				dia(juan, TipoEvento.COMIDA_REGISTRADA, LUNES, 2),
				dia(juan, TipoEvento.COMIDA_REGISTRADA, HOY, 1),
				// De la semana pasada: cuenta para la racha pero no para los números de la semana.
				dia(juan, TipoEvento.COMIDA_REGISTRADA, LUNES.minusDays(1), 3));
		// El plan asigna 2 comidas por día de lunes a viernes: lunes a viernes son 10 asignadas, 3 registradas.
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of(
				new ComidasDelDia(juan.getId(), DiaSemana.LUNES, 2), new ComidasDelDia(juan.getId(), DiaSemana.MARTES, 2),
				new ComidasDelDia(juan.getId(), DiaSemana.MIERCOLES, 2), new ComidasDelDia(juan.getId(), DiaSemana.JUEVES, 2),
				new ComidasDelDia(juan.getId(), DiaSemana.VIERNES, 2), new ComidasDelDia(juan.getId(), DiaSemana.SABADO, 5)));

		List<AlumnoTableroResponse> tablero = service.tablero(coachA);

		assertThat(tablero).singleElement().satisfies(f -> {
			assertThat(f.alumnoId()).isEqualTo(juan.getId());
			assertThat(f.nombre()).isEqualTo("Juan");
			assertThat(f.entrenamientosSemana()).isEqualTo(2);
			// Sábado todavía no transcurrió: no entra en el denominador.
			assertThat(f.adherenciaAlimentaria()).isEqualTo(0.3);
			assertThat(f.ultimaActividad()).isEqualTo(HOY);
			assertThat(f.inactivo()).isFalse();
			// Del lunes al viernes hay 4 días vacíos: la racha vigente es solo la de hoy.
			assertThat(f.rachaActual()).isEqualTo(1);
		});
	}

	@Test
	void sinPlanVigenteLaAdherenciaEsNullYNoCero() {
		Alumno juan = alumno("Juan");
		conAlumnos(coachA, juan);
		conActividad(dia(juan, TipoEvento.COMIDA_REGISTRADA, HOY, 1));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		assertThat(service.tablero(coachA)).singleElement()
				.satisfies(f -> assertThat(f.adherenciaAlimentaria()).isNull());
	}

	@Test
	void laAdherenciaNoPasaDe1AunqueSeRegistrenMasComidasQueLasAsignadas() {
		Alumno juan = alumno("Juan");
		conAlumnos(coachA, juan);
		conActividad(dia(juan, TipoEvento.COMIDA_REGISTRADA, HOY, 9));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection()))
				.thenReturn(List.of(new ComidasDelDia(juan.getId(), DiaSemana.LUNES, 2)));

		assertThat(service.tablero(coachA)).singleElement()
				.satisfies(f -> assertThat(f.adherenciaAlimentaria()).isEqualTo(1.0));
	}

	@Test
	void elTableroSoloPideLaActividadDeLosUltimos400DiasContadosDesdeHoy() {
		Alumno juan = alumno("Juan");
		conAlumnos(coachA, juan);
		conActividad();
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		service.tablero(coachA);

		verify(eventoRepository).resumenPorDia(anyCollection(), anyCollection(), eq(HOY.minusDays(400)));
	}

	@Test
	void unCoachSinAlumnosActivosRecibeUnTableroVacioSinConsultarNada() {
		conAlumnos(coachB);

		assertThat(service.tablero(coachB)).isEmpty();
		verify(eventoRepository, never()).resumenPorDia(anyCollection(), anyCollection(), any(LocalDate.class));
		verify(alertaRepository, never()).insertarSiNoExisten(any(), any(), any(), any(), any(), any());
	}

	@Test
	void elTableroConsultaSoloLosAlumnosDelCoachDelTokenYNoMezclaOtros() {
		Alumno deA = alumno("Ana");
		conAlumnos(coachA, deA);
		conAlumnos(coachB);
		conActividad();
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		assertThat(service.tablero(coachB)).isEmpty();
		assertThat(service.tablero(coachA)).extracting(AlumnoTableroResponse::alumnoId).containsExactly(deA.getId());
		verify(alumnoRepository).findActivosConConsentimientoDelCoach(coachB);
		verify(eventoRepository).resumenPorDia(eq(List.of(deA.getId())), anyCollection(), any(LocalDate.class));
	}

	@Test
	void unAlumnoInactivoGeneraSusAlertasEnUnaSolaInsercionYLasDevuelveAbiertas() {
		Alumno juan = alumno("Juan");
		Alumno ana = alumno("Ana");
		conAlumnos(coachA, juan, ana);
		// Juan: racha de 3 días que terminó hace 4 (cortada) y sin entrenar esta semana (el lunes fue hace 4). Ana: al día.
		conActividad(dia(juan, TipoEvento.ENTRENAMIENTO_FINALIZADO, HOY.minusDays(6), 1),
				dia(juan, TipoEvento.COMIDA_REGISTRADA, HOY.minusDays(5), 1),
				dia(juan, TipoEvento.COMIDA_REGISTRADA, HOY.minusDays(4), 1),
				dia(ana, TipoEvento.ENTRENAMIENTO_FINALIZADO, HOY, 1));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		List<AlumnoTableroResponse> tablero = service.tablero(coachA);

		ArgumentCaptor<UUID[]> alumnos = ArgumentCaptor.forClass(UUID[].class);
		ArgumentCaptor<String[]> tipos = ArgumentCaptor.forClass(String[].class);
		ArgumentCaptor<LocalDate[]> semanas = ArgumentCaptor.forClass(LocalDate[].class);
		ArgumentCaptor<Integer[]> valores = ArgumentCaptor.forClass(Integer[].class);
		verify(alertaRepository).insertarSiNoExisten(any(), alumnos.capture(), tipos.capture(), semanas.capture(),
				valores.capture(), eq(clock.instant()));
		assertThat(alumnos.getValue()).containsOnly(juan.getId());
		assertThat(tipos.getValue()).containsExactlyInAnyOrder("INACTIVIDAD", "SIN_ENTRENAR", "RACHA_PERDIDA");
		assertThat(semanas.getValue()).containsOnly(LUNES);
		assertThat(valores.getValue()).containsExactlyInAnyOrder(4, null, 3);
		assertThat(tablero).extracting(AlumnoTableroResponse::nombre).containsExactly("Ana", "Juan");
		assertThat(tablero.get(1).inactivo()).isTrue();
		assertThat(tablero.get(0).inactivo()).isFalse();
	}

	@Test
	void unAlumnoAlDiaNoInsertaAlertas() {
		Alumno ana = alumno("Ana");
		conAlumnos(coachA, ana);
		conActividad(dia(ana, TipoEvento.ENTRENAMIENTO_FINALIZADO, HOY, 1));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		service.tablero(coachA);

		verify(alertaRepository, never()).insertarSiNoExisten(any(), any(), any(), any(), any(), any());
	}

	@Test
	void elDiaYLaSemanaSeCortanConLaZonaDelAlumnoNoConUTC() {
		// Lunes 2026-11-02 02:00 UTC: en Buenos Aires todavía es domingo 1 a la noche (semana vieja) y en Auckland ya es
		// lunes 2 a la tarde (semana nueva).
		Clock domingoUtc = Clock.fixed(Instant.parse("2026-11-02T02:00:00Z"), ZoneOffset.UTC);
		TableroService conOtroReloj = new TableroService(alumnoRepository, eventoRepository, comidaRepository,
				alertaRepository, domingoUtc);
		Alumno buenosAires = alumno("Bruno");
		Alumno auckland = alumno("Alicia");
		auckland.cambiarZonaHoraria("Pacific/Auckland");
		conAlumnos(coachA, buenosAires, auckland);
		// Ambos entrenaron el domingo 1: para Bruno es de esta semana y para Alicia, de la anterior.
		conActividad(dia(buenosAires, TipoEvento.ENTRENAMIENTO_FINALIZADO, LocalDate.of(2026, 11, 1), 1),
				dia(auckland, TipoEvento.ENTRENAMIENTO_FINALIZADO, LocalDate.of(2026, 11, 1), 1));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());

		List<AlumnoTableroResponse> tablero = conOtroReloj.tablero(coachA);

		assertThat(tablero).extracting(AlumnoTableroResponse::nombre).containsExactly("Alicia", "Bruno");
		assertThat(tablero.get(0).entrenamientosSemana()).isZero();
		assertThat(tablero.get(1).entrenamientosSemana()).isEqualTo(1);
	}
}
