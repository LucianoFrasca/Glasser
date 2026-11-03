package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import com.glasser.domain.engagement.dto.ResumenSemanalResponse;
import com.glasser.domain.engagement.entity.ResumenSemanal;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.domain.engagement.repository.ResumenSemanalRepository;
import com.glasser.domain.engagement.repository.ResumenSemanalRepository.TotalesDeEntrenamiento;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository.ComidasDelDia;
import com.glasser.domain.progreso.entity.RegistroPeso;
import com.glasser.domain.progreso.repository.RegistroPesoRepository;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResumenSemanalServiceTests {

	/** Miércoles 2026-11-04 15:00 UTC (12:00 en Buenos Aires): la semana del 2026-10-26 ya se puede guardar. */
	private static final LocalDate SEMANA = LocalDate.of(2026, 10, 26);
	private static final LocalDate DOMINGO = LocalDate.of(2026, 11, 1);

	private final Clock clock = Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneOffset.UTC);
	private final UUID coachA = UUID.randomUUID();
	private final UUID coachB = UUID.randomUUID();

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private EventoActividadRepository eventoRepository;
	@Mock
	private ComidaPlanificadaRepository comidaRepository;
	@Mock
	private RegistroPesoRepository pesoRepository;
	@Mock
	private ResumenSemanalRepository resumenRepository;

	private ResumenSemanalService service;

	@BeforeEach
	void setUp() {
		service = new ResumenSemanalService(alumnoRepository, eventoRepository, comidaRepository, pesoRepository,
				resumenRepository, clock);
	}

	private Alumno alumno(String zona) {
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		Alumno alumno = new Alumno(usuario, new Coach(usuarioCoach), clock.instant().minusSeconds(90L * 86_400));
		ReflectionTestUtils.setField(alumno, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
		ReflectionTestUtils.setField(alumno, "consentimientoEn", clock.instant().minusSeconds(90L * 86_400));
		ReflectionTestUtils.setField(alumno, "zonaHoraria", zona);
		return alumno;
	}

	private Alumno alumnoDeCoachA() {
		Alumno alumno = alumno("America/Argentina/Buenos_Aires");
		when(alumnoRepository.findActivoConConsentimientoDelCoach(alumno.getId(), coachA))
				.thenReturn(Optional.of(alumno));
		return alumno;
	}

	private static ResumenSemanal resumenGuardado(int entrenamientos, int comidasRegistradas, int comidasAsignadas) {
		ResumenSemanal resumen = BeanUtils.instantiateClass(ResumenSemanal.class);
		ReflectionTestUtils.setField(resumen, "semanaInicio", SEMANA);
		ReflectionTestUtils.setField(resumen, "entrenamientos", entrenamientos);
		ReflectionTestUtils.setField(resumen, "series", entrenamientos * 3);
		ReflectionTestUtils.setField(resumen, "volumenKg", new BigDecimal("1200.00"));
		ReflectionTestUtils.setField(resumen, "comidasRegistradas", comidasRegistradas);
		ReflectionTestUtils.setField(resumen, "comidasAsignadas", comidasAsignadas);
		ReflectionTestUtils.setField(resumen, "rachaAlCierre", 4);
		ReflectionTestUtils.setField(resumen, "calculadoEn", Instant.parse("2026-11-02T10:00:00Z"));
		return resumen;
	}

	private static TotalesDeEntrenamiento totales(long entrenamientos, long series, String volumen) {
		return new TotalesDeEntrenamiento() {
			@Override
			public long getEntrenamientos() {
				return entrenamientos;
			}

			@Override
			public long getSeries() {
				return series;
			}

			@Override
			public BigDecimal getVolumenKg() {
				return new BigDecimal(volumen);
			}
		};
	}

	private static RegistroPeso peso(String kg) {
		RegistroPeso peso = BeanUtils.instantiateClass(RegistroPeso.class);
		ReflectionTestUtils.setField(peso, "kg", new BigDecimal(kg));
		return peso;
	}

	/** La semana todavía no está guardada: la primera lectura la calcula, la inserta y la vuelve a leer. */
	private void sinFotoGuardada(UUID alumnoId, LocalDate lunes) {
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(alumnoId, lunes))
				.thenReturn(Optional.empty(), Optional.of(resumenGuardado(0, 0, 0)));
	}

	private void conClockEn(String instante) {
		service = new ResumenSemanalService(alumnoRepository, eventoRepository, comidaRepository, pesoRepository,
				resumenRepository, Clock.fixed(Instant.parse(instante), ZoneOffset.UTC));
	}

	private void semanaSinNada(UUID alumnoId) {
		when(resumenRepository.totalesDeEntrenamiento(eq(alumnoId), any(), any())).thenReturn(totales(0, 0, "0"));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());
		when(eventoRepository.fechasConActividad(eq(alumnoId), anyCollection(), any())).thenReturn(List.of());
	}

	// ---- aislamiento ----

	@Test
	void coachBNoVeElResumenDeUnAlumnoDeCoachAYRecibeElMismo404QueConUnoInexistente() {
		Alumno deCoachA = alumnoDeCoachA();

		assertThatThrownBy(() -> service.delCoach(coachB, deCoachA.getId(), "2026-10-26"))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.delCoach(coachA, UUID.randomUUID(), "2026-10-26"))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verifyNoInteractions(resumenRepository, eventoRepository, comidaRepository, pesoRepository);
	}

	@Test
	void elCoachDelAlumnoLoVeConElResumenGuardado() {
		Alumno juan = alumnoDeCoachA();
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(3, 6, 12)));

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get().satisfies(r -> {
			assertThat(r.entrenamientos()).isEqualTo(3);
			assertThat(r.adherenciaAlimentaria()).isEqualTo(0.5);
		});
	}

	@Test
	void unAlumnoDeBajaOInexistenteEsNoEncontradoYSinConsentimientoSeExigeElConsentimiento() {
		Alumno baja = alumno("America/Argentina/Buenos_Aires");
		ReflectionTestUtils.setField(baja, "estado", EstadoAlumno.BAJA);
		Alumno sinConsentimiento = alumno("America/Argentina/Buenos_Aires");
		ReflectionTestUtils.setField(sinConsentimiento, "consentimientoEn", null);
		when(alumnoRepository.findById(baja.getId())).thenReturn(Optional.of(baja));
		when(alumnoRepository.findById(sinConsentimiento.getId())).thenReturn(Optional.of(sinConsentimiento));

		assertThatThrownBy(() -> service.delAlumno(baja.getId(), null)).isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.delAlumno(UUID.randomUUID(), null))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.delAlumno(sinConsentimiento.getId(), null))
				.isInstanceOf(ConsentimientoRequeridoException.class);
		verifyNoInteractions(resumenRepository, pesoRepository);
	}

	// ---- qué semana ----

	@Test
	void sinSemanaDevuelveLaUltimaSemanaCerrada() {
		Alumno juan = alumno("America/Argentina/Buenos_Aires");
		when(alumnoRepository.findById(juan.getId())).thenReturn(Optional.of(juan));
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(2, 0, 0)));

		Optional<ResumenSemanalResponse> respuesta = service.delAlumno(juan.getId(), null);

		assertThat(respuesta).get().satisfies(r -> {
			assertThat(r.semanaInicio()).isEqualTo(SEMANA);
			assertThat(r.semanaFin()).isEqualTo(DOMINGO);
		});
	}

	@Test
	void unaSemanaQueNoEsLunesOConFormatoInvalidoEsUnaValidacion() {
		Alumno juan = alumnoDeCoachA();

		for (String invalida : List.of("2026-10-27", "26/10/2026", "2026-02-30", "", "ayer")) {
			assertThatThrownBy(() -> service.delCoach(coachA, juan.getId(), invalida))
					.as(invalida).isInstanceOf(ValidacionException.class);
		}
		verifyNoInteractions(resumenRepository);
	}

	@Test
	void laSemanaEnCursoYLaFuturaNoTienenResumenYNoCalculanNada() {
		Alumno juan = alumnoDeCoachA();

		assertThat(service.delCoach(coachA, juan.getId(), "2026-11-02")).isEmpty();
		assertThat(service.delCoach(coachA, juan.getId(), "2026-11-09")).isEmpty();
		verifyNoInteractions(resumenRepository, eventoRepository);
	}

	@Test
	void unaSemanaDeHaceMasDeDoceSemanasNoTieneResumen() {
		Alumno juan = alumnoDeCoachA();
		ReflectionTestUtils.setField(juan, "consentimientoEn", Instant.parse("2025-01-01T00:00:00Z"));

		// Hoy es miércoles 2026-11-04: doce semanas atrás es el lunes 2026-08-10.
		assertThat(service.delCoach(coachA, juan.getId(), "2026-08-03")).isEmpty();
		verifyNoInteractions(resumenRepository);
	}

	@Test
	void unaSemanaAnteriorALaDelConsentimientoNoTieneResumen() {
		Alumno juan = alumnoDeCoachA();
		// Consentimiento el miércoles 2026-10-21: antes del lunes 2026-10-19 no hay nada que resumir.
		ReflectionTestUtils.setField(juan, "consentimientoEn", Instant.parse("2026-10-21T15:00:00Z"));

		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), LocalDate.of(2026, 10, 19)))
				.thenReturn(Optional.of(resumenGuardado(1, 0, 0)));

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-12")).isEmpty();
		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-19")).isPresent();
		verify(resumenRepository, never()).findByAlumnoIdAndSemanaInicio(juan.getId(), LocalDate.of(2026, 10, 12));
	}

	@Test
	void laSemanaSeCierraConLaZonaDelAlumnoYNoConUTC() {
		// En Los Ángeles todavía es domingo 2026-11-01 (18:00): la semana del 26/10 no cerró y la última cerrada es la del 19/10.
		Clock domingoEnLosAngeles = Clock.fixed(Instant.parse("2026-11-02T01:00:00Z"), ZoneOffset.UTC);
		service = new ResumenSemanalService(alumnoRepository, eventoRepository, comidaRepository, pesoRepository,
				resumenRepository, domingoEnLosAngeles);
		Alumno juan = alumno("America/Los_Angeles");
		when(alumnoRepository.findById(juan.getId())).thenReturn(Optional.of(juan));
		LocalDate lunesAnterior = LocalDate.of(2026, 10, 19);
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), lunesAnterior))
				.thenReturn(Optional.of(resumenGuardado(1, 0, 0)));

		assertThat(service.delAlumno(juan.getId(), "2026-10-26")).isEmpty();
		assertThat(service.delAlumno(juan.getId(), null)).isPresent();
		verify(resumenRepository).findByAlumnoIdAndSemanaInicio(juan.getId(), lunesAnterior);
	}

	// ---- la foto ----

	@Test
	void unaSemanaYaGuardadaSeDevuelveSinRecalcularNiVolverAEscribir() {
		Alumno juan = alumnoDeCoachA();
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(3, 5, 10)));

		service.delCoach(coachA, juan.getId(), "2026-10-26");

		verify(resumenRepository, never()).totalesDeEntrenamiento(any(), any(), any());
		verify(resumenRepository, never()).insertarSiNoExiste(any(), any(), any(), anyInt(), anyInt(), any(), anyInt(),
				anyInt(), anyInt(), any());
		verifyNoInteractions(eventoRepository, comidaRepository);
	}

	@Test
	void laPrimeraLecturaCalculaLaSemanaYLaGuardaConSusTotales() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		when(resumenRepository.totalesDeEntrenamiento(juan.getId(), SEMANA, DOMINGO))
				.thenReturn(totales(3, 9, "1850.50"));
		when(eventoRepository.countByAlumnoIdAndTipoAndFechaLocalBetween(juan.getId(), TipoEvento.COMIDA_REGISTRADA,
				SEMANA, DOMINGO)).thenReturn(8L);
		// Plan con 2 comidas el lunes y 3 el sábado: 5 asignadas en los 7 días.
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of(
				new ComidasDelDia(juan.getId(), DiaSemana.LUNES, 2), new ComidasDelDia(juan.getId(), DiaSemana.SABADO, 3)));
		// Lunes, martes y domingo con actividad: el miércoles a sábado sin nada corta, el domingo vale 1.
		when(eventoRepository.fechasConActividad(eq(juan.getId()), anyCollection(), eq(DOMINGO)))
				.thenReturn(List.of(SEMANA, SEMANA.plusDays(1), DOMINGO));

		service.delCoach(coachA, juan.getId(), "2026-10-26");

		ArgumentCaptor<Integer> enteros = ArgumentCaptor.forClass(Integer.class);
		verify(resumenRepository).insertarSiNoExiste(any(UUID.class), eq(juan.getId()), eq(SEMANA), enteros.capture(),
				enteros.capture(), eq(new BigDecimal("1850.50")), enteros.capture(), enteros.capture(),
				enteros.capture(), any(Instant.class));
		// entrenamientos, series, comidas registradas, comidas asignadas y racha al cierre, en ese orden.
		assertThat(enteros.getAllValues()).containsExactly(3, 9, 8, 5, 1);
	}

	@Test
	void unaSemanaSinActividadSeGuardaConCerosYSinAdherencia() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		when(resumenRepository.totalesDeEntrenamiento(juan.getId(), SEMANA, DOMINGO)).thenReturn(totales(0, 0, "0"));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());
		when(eventoRepository.fechasConActividad(eq(juan.getId()), anyCollection(), eq(DOMINGO))).thenReturn(List.of());

		Optional<ResumenSemanalResponse> respuesta = service.delCoach(coachA, juan.getId(), "2026-10-26");

		assertThat(respuesta).isPresent();
		ArgumentCaptor<Integer> enteros = ArgumentCaptor.forClass(Integer.class);
		verify(resumenRepository).insertarSiNoExiste(any(UUID.class), eq(juan.getId()), eq(SEMANA), enteros.capture(),
				enteros.capture(), eq(BigDecimal.ZERO), enteros.capture(), enteros.capture(), enteros.capture(),
				any(Instant.class));
		assertThat(enteros.getAllValues()).containsOnly(0);
	}

	@Test
	void laAdherenciaAlimentariaEsNullSiElPlanNoAsignaComidasYTieneTopeEnUno() {
		Alumno juan = alumnoDeCoachA();
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(0, 4, 0)), Optional.of(resumenGuardado(0, 9, 7)));

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.adherenciaAlimentaria()).isNull());
		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.adherenciaAlimentaria()).isEqualTo(1.0));
	}

	// ---- variación de peso ----

	private void pesos(Alumno juan, String deLaSemana, String previo) {
		when(pesoRepository.findFirstByAlumnoIdAndFechaBetweenOrderByFechaDesc(juan.getId(), SEMANA, DOMINGO))
				.thenReturn(Optional.ofNullable(deLaSemana).map(ResumenSemanalServiceTests::peso));
		when(pesoRepository.findFirstByAlumnoIdAndFechaLessThanOrderByFechaDesc(juan.getId(), SEMANA))
				.thenReturn(Optional.ofNullable(previo).map(ResumenSemanalServiceTests::peso));
	}

	@Test
	void laVariacionDePesoEsElUltimoDeLaSemanaMenosElUltimoAnteriorSinLimiteDeAntiguedad() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		semanaSinNada(juan.getId());
		pesos(juan, "78.4", "80.0");

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.variacionPesoKg()).isEqualByComparingTo("-1.6"));
	}

	@Test
	void sinPesoPrevioLaVariacionEsNullYNoCero() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		semanaSinNada(juan.getId());
		pesos(juan, "78.4", null);

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.variacionPesoKg()).isNull());
	}

	@Test
	void sinPesoEnLaSemanaLaVariacionEsNullAunqueHayaUnoPrevio() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		semanaSinNada(juan.getId());
		pesos(juan, null, "80.0");

		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.variacionPesoKg()).isNull());
	}

	@Test
	void laVariacionDePesoSeCalculaEnCadaLecturaAunqueLaFotoYaEsteGuardada() {
		Alumno juan = alumnoDeCoachA();
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(3, 5, 10)));
		pesos(juan, "78.4", "80.0");
		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get()
				.satisfies(r -> assertThat(r.variacionPesoKg()).isEqualByComparingTo("-1.6"));

		// El alumno borró su peso de la semana: la misma foto ya no muestra variación y el resto no cambia.
		pesos(juan, null, "80.0");
		assertThat(service.delCoach(coachA, juan.getId(), "2026-10-26")).get().satisfies(r -> {
			assertThat(r.variacionPesoKg()).isNull();
			assertThat(r.entrenamientos()).isEqualTo(3);
			assertThat(r.comidasRegistradas()).isEqualTo(5);
		});
		verify(resumenRepository, never()).insertarSiNoExiste(any(), any(), any(), anyInt(), anyInt(), any(),
				anyInt(), anyInt(), anyInt(), any());
	}

	// ---- cuándo se guarda la foto ----

	@Test
	void duranteLosDosDiasPosterioresAlCierreLaSemanaSeCalculaEnCadaLecturaYNoSeGuarda() {
		Alumno juan = alumnoDeCoachA();
		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA)).thenReturn(Optional.empty());
		when(eventoRepository.countByAlumnoIdAndTipoAndFechaLocalBetween(juan.getId(), TipoEvento.COMIDA_REGISTRADA,
				SEMANA, DOMINGO)).thenReturn(2L, 3L);
		when(resumenRepository.totalesDeEntrenamiento(juan.getId(), SEMANA, DOMINGO)).thenReturn(totales(0, 0, "0"));
		when(comidaRepository.contarPorDiaDelPlanVigente(anyCollection())).thenReturn(List.of());
		when(eventoRepository.fechasConActividad(eq(juan.getId()), anyCollection(), eq(DOMINGO))).thenReturn(List.of());

		// Lunes 00:01 en Buenos Aires: todavía no sincronizó lo del domingo.
		conClockEn("2026-11-02T03:01:00Z");
		ResumenSemanalResponse lunes = service.delCoach(coachA, juan.getId(), "2026-10-26").orElseThrow();
		// Martes: llegó una comida más y la lectura la refleja.
		conClockEn("2026-11-03T15:00:00Z");
		ResumenSemanalResponse martes = service.delCoach(coachA, juan.getId(), "2026-10-26").orElseThrow();

		assertThat(lunes.comidasRegistradas()).isEqualTo(2);
		assertThat(martes.comidasRegistradas()).isEqualTo(3);
		assertThat(lunes.calculadoEn()).isEqualTo(Instant.parse("2026-11-02T03:01:00Z"));
		assertThat(martes.calculadoEn()).isEqualTo(Instant.parse("2026-11-03T15:00:00Z"));
		verify(resumenRepository, never()).insertarSiNoExiste(any(), any(), any(), anyInt(), anyInt(), any(),
				anyInt(), anyInt(), anyInt(), any());
	}

	@Test
	void desdeElMiercolesLaPrimeraLecturaGuardaLaFotoYLasSiguientesNoRecalculan() {
		Alumno juan = alumnoDeCoachA();
		sinFotoGuardada(juan.getId(), SEMANA);
		semanaSinNada(juan.getId());
		// El clock del test es el miércoles 2026-11-04.
		service.delCoach(coachA, juan.getId(), "2026-10-26");

		verify(resumenRepository).insertarSiNoExiste(any(UUID.class), eq(juan.getId()), eq(SEMANA), anyInt(), anyInt(),
				any(BigDecimal.class), anyInt(), anyInt(), anyInt(), any(Instant.class));

		when(resumenRepository.findByAlumnoIdAndSemanaInicio(juan.getId(), SEMANA))
				.thenReturn(Optional.of(resumenGuardado(0, 0, 0)));
		service.delCoach(coachA, juan.getId(), "2026-10-26");

		verify(resumenRepository, org.mockito.Mockito.times(1)).totalesDeEntrenamiento(any(), any(), any());
	}
}
