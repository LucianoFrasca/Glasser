package com.glasser.domain.progreso.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.RegistroPesoRequest;
import com.glasser.domain.progreso.dto.RegistroPesoResponse;
import com.glasser.domain.progreso.entity.RegistroPeso;
import com.glasser.domain.progreso.repository.RegistroPesoRepository;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProgresoPesoServiceTests {

	private static final LocalDate HOY = LocalDate.of(2026, 10, 30);

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private RegistroPesoRepository pesoRepository;
	@Mock
	private EventoActividadService eventoService;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC);

	private RegistroPesoService service;
	private Coach coach;
	private Alumno alumno;
	private Alumno otroAlumno;

	@BeforeEach
	void setUp() {
		service = new RegistroPesoService(alumnoRepository, pesoRepository, eventoService, clock);
		coach = coach();
		alumno = alumno(coach, true);
		otroAlumno = alumno(coach, true);
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(otroAlumno.getId())).thenReturn(Optional.of(otroAlumno));
		when(alumnoRepository.buscarParaRegistrar(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
	}

	// ---- helpers ----

	private static <T> T conId(T entidad) {
		ReflectionTestUtils.setField(entidad, "id", UUID.randomUUID());
		return entidad;
	}

	private Coach coach() {
		Usuario usuario = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		return conId(new Coach(usuario));
	}

	private Alumno alumno(Coach duenio, boolean conConsentimiento) {
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Alumno nuevo = conId(new Alumno(usuario, duenio, clock.instant()));
		ReflectionTestUtils.setField(nuevo, "estado", EstadoAlumno.ACTIVO);
		if (conConsentimiento) {
			ReflectionTestUtils.setField(nuevo, "consentimientoEn", clock.instant());
		}
		return nuevo;
	}

	private RegistroPeso peso(UUID id, Alumno duenio, LocalDate fecha, String kg) {
		RegistroPeso p = BeanUtils.instantiateClass(RegistroPeso.class);
		ReflectionTestUtils.setField(p, "id", id);
		ReflectionTestUtils.setField(p, "alumno", duenio);
		ReflectionTestUtils.setField(p, "fecha", fecha);
		ReflectionTestUtils.setField(p, "kg", new BigDecimal(kg));
		return p;
	}

	private static RegistroPesoRequest request(String kg) {
		return new RegistroPesoRequest(UUID.randomUUID(), new BigDecimal(kg));
	}

	// ---- guardar: camino feliz y reglas ----

	@Test
	void guardarUnPesoDeUnDiaSinPesoLoCreaYDevuelveCreadoConUnDecimal() {
		RegistroPesoRequest request = request("72");

		ResultadoDeAlta<RegistroPesoResponse> resultado = service.guardar(alumno.getId(), HOY, request);

		assertThat(resultado.creado()).isTrue();
		assertThat(resultado.recurso()).isEqualTo(new RegistroPesoResponse(request.id(), HOY, new BigDecimal("72.0")));
		verify(pesoRepository).guardar(eq(request.id()), eq(alumno.getId()), eq(HOY), eq(new BigDecimal("72.0")),
				any(Instant.class));
		verify(eventoService).registrarEnFecha(alumno.getId(), TipoEvento.PESO_REGISTRADO, request.id(), HOY);
	}

	@Test
	void guardarElPesoDeUnDiaQueYaTeniaPesoReemplazaConLaUltimaEscrituraYNoEsCreado() {
		when(pesoRepository.existsByAlumnoIdAndFecha(alumno.getId(), HOY)).thenReturn(true);
		RegistroPesoRequest nuevo = request("72.5");

		ResultadoDeAlta<RegistroPesoResponse> resultado = service.guardar(alumno.getId(), HOY, nuevo);

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().kg()).isEqualByComparingTo("72.5");
		verify(pesoRepository).guardar(eq(nuevo.id()), eq(alumno.getId()), eq(HOY), eq(new BigDecimal("72.5")),
				any(Instant.class));
		verifyNoInteractions(eventoService);
	}

	@Test
	void repetirElMismoIdYFechaEsIdempotenteDa200ConLoMismo() {
		RegistroPesoRequest request = request("72.5");
		when(pesoRepository.findById(request.id())).thenReturn(Optional.of(peso(request.id(), alumno, HOY, "72.5")));
		when(pesoRepository.existsByAlumnoIdAndFecha(alumno.getId(), HOY)).thenReturn(true);

		ResultadoDeAlta<RegistroPesoResponse> resultado = service.guardar(alumno.getId(), HOY, request);

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso()).isEqualTo(new RegistroPesoResponse(request.id(), HOY, new BigDecimal("72.5")));
	}

	@Test
	void unIdDeOtroAlumnoResponde404YNoEscribe() {
		RegistroPesoRequest request = request("72.5");
		when(pesoRepository.findById(request.id())).thenReturn(Optional.of(peso(request.id(), otroAlumno, HOY, "80")));

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(pesoRepository, never()).guardar(any(), any(), any(), any(), any());
	}

	@Test
	void unIdQueYaEsDeOtraFechaDelMismoAlumnoSeRechazaConValidacion() {
		RegistroPesoRequest request = request("72.5");
		when(pesoRepository.findById(request.id()))
				.thenReturn(Optional.of(peso(request.id(), alumno, HOY.minusDays(1), "72")));

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request)).isInstanceOf(ValidacionException.class);
		verify(pesoRepository, never()).guardar(any(), any(), any(), any(), any());
	}

	@Test
	void unaViolacionDeLaPkPorUnIdTomadoEnLaCarreraResponde404() {
		RegistroPesoRequest request = request("72");
		ConstraintViolationException causa = new ConstraintViolationException("dup", null, "registro_peso_pkey");
		when(pesoRepository.guardar(any(), any(), any(), any(), any()))
				.thenThrow(new DataIntegrityViolationException("dup", causa));

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "19.9", "500.1", "0", "-5", "72.55", "72.123" })
	void unPesoFueraDeRangoOConMasDeUnDecimalSeRechazaSinEscribir(String kg) {
		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request(kg)))
				.isInstanceOf(ValidacionException.class);
		verify(pesoRepository, never()).guardar(any(), any(), any(), any(), any());
	}

	@ParameterizedTest
	@ValueSource(strings = { "20", "500", "72.50", "72.0", "99.9" })
	void losExtremosYLosCerosDeMasSeAceptan(String kg) {
		assertThat(service.guardar(alumno.getId(), HOY, request(kg)).creado()).isTrue();
	}

	@Test
	void laFechaPuedeSerDeHoyYDeHasta7DiasAtrasPeroNoDeMas() {
		service.guardar(alumno.getId(), HOY, request("72"));
		service.guardar(alumno.getId(), HOY.minusDays(7), request("72"));

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY.minusDays(8), request("72")))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void unaFechaFuturaSeRechazaPeroLaToleranciaDeRelojDe5MinutosPermiteElDiaSiguienteSoloCercaDeLaMedianoche() {
		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY.plusDays(1), request("72")))
				.isInstanceOf(ValidacionException.class);

		Clock casiMedianoche = Clock.fixed(Instant.parse("2026-10-30T23:57:00Z"), ZoneOffset.UTC);
		RegistroPesoService cercaDeMedianoche = new RegistroPesoService(alumnoRepository, pesoRepository, eventoService, casiMedianoche);
		assertThat(cercaDeMedianoche.guardar(alumno.getId(), HOY.plusDays(1), request("72")).creado()).isTrue();
		assertThatThrownBy(() -> cercaDeMedianoche.guardar(alumno.getId(), HOY.plusDays(2), request("72")))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void sinConsentimientoNoSeGuardaElPeso() {
		Alumno sinConsentimiento = alumno(coach, false);
		when(alumnoRepository.buscarParaRegistrar(sinConsentimiento.getId())).thenReturn(Optional.of(sinConsentimiento));

		assertThatThrownBy(() -> service.guardar(sinConsentimiento.getId(), HOY, request("72")))
				.isInstanceOf(ConsentimientoRequeridoException.class);
		verify(pesoRepository, never()).guardar(any(), any(), any(), any(), any());
	}

	@Test
	void guardarElPesoTomaElLockDelAlumnoYUnLockVencidoResponde409() {
		when(alumnoRepository.buscarParaRegistrar(alumno.getId()))
				.thenThrow(new org.springframework.dao.CannotAcquireLockException("timeout"));

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request("72")))
				.isInstanceOf(com.glasser.shared.error.ConflictoDeConcurrenciaException.class);
		verify(pesoRepository, never()).guardar(any(), any(), any(), any(), any());
		verifyNoInteractions(eventoService);
	}

	@Test
	void unAlumnoDadoDeBajaSeTrataComoInexistente() {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);

		assertThatThrownBy(() -> service.guardar(alumno.getId(), HOY, request("72")))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.listar(alumno.getId(), null, null))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.borrar(alumno.getId(), HOY)).isInstanceOf(RecursoNoEncontradoException.class);
	}

	// ---- listar ----

	@Test
	void listarSinRangoUsaLosUltimos90DiasDeHoy() {
		when(pesoRepository.findByAlumnoIdAndFechaBetweenOrderByFecha(alumno.getId(), HOY.minusDays(90), HOY))
				.thenReturn(List.of(peso(UUID.randomUUID(), alumno, HOY, "72.5")));

		List<RegistroPesoResponse> pesos = service.listar(alumno.getId(), null, null);

		assertThat(pesos).hasSize(1);
		assertThat(pesos.get(0).kg()).isEqualByComparingTo("72.5");
	}

	@Test
	void listarConUnRangoInvertidoOMayorA366DiasSeRechaza() {
		assertThatThrownBy(() -> service.listar(alumno.getId(), HOY, HOY.minusDays(1)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.listar(alumno.getId(), HOY.minusDays(367), HOY))
				.isInstanceOf(ValidacionException.class);
		service.listar(alumno.getId(), HOY.minusDays(366), HOY);
	}

	@Test
	void elCoachDelAlumnoLeeSusPesos() {
		when(pesoRepository.findByAlumnoIdAndFechaBetweenOrderByFecha(alumno.getId(), HOY.minusDays(90), HOY))
				.thenReturn(List.of(peso(UUID.randomUUID(), alumno, HOY, "72.5")));

		assertThat(service.listarParaCoach(coach.getId(), alumno.getId(), null, null)).hasSize(1);
	}

	@Test
	void unCoachAjenoNoLeeLosPesosDeUnAlumnoDeOtroCoachYRecibe404() {
		Coach otroCoach = coach();

		assertThatThrownBy(() -> service.listarParaCoach(otroCoach.getId(), alumno.getId(), null, null))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(pesoRepository, never()).findByAlumnoIdAndFechaBetweenOrderByFecha(any(), any(), any());
	}

	// ---- borrar ----

	@Test
	void borrarElPesoDeUnaFechaConPesoNoLanzaNada() {
		when(pesoRepository.borrar(alumno.getId(), HOY)).thenReturn(1);

		service.borrar(alumno.getId(), HOY);

		verify(pesoRepository).borrar(alumno.getId(), HOY);
	}

	@Test
	void borrarUnaFechaSinPesoDelAlumnoResponde404() {
		when(pesoRepository.borrar(alumno.getId(), HOY)).thenReturn(0);

		assertThatThrownBy(() -> service.borrar(alumno.getId(), HOY)).isInstanceOf(RecursoNoEncontradoException.class);
	}
}
