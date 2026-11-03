package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.dto.AlertaResponse;
import com.glasser.domain.engagement.entity.AlertaInactividad;
import com.glasser.domain.engagement.entity.EstadoAlerta;
import com.glasser.domain.engagement.entity.TipoAlerta;
import com.glasser.domain.engagement.repository.AlertaInactividadRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlertaCoachServiceTests {

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC);
	private final UUID coachA = UUID.randomUUID();
	private final UUID coachB = UUID.randomUUID();
	private final UUID alumnoId = UUID.randomUUID();

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private AlertaInactividadRepository alertaRepository;

	private AlertaCoachService service;

	@BeforeEach
	void setUp() {
		service = new AlertaCoachService(alumnoRepository, alertaRepository, clock);
	}

	private AlertaInactividad alerta(EstadoAlerta estado, Instant vistaEn) {
		AlertaInactividad alerta = BeanUtils.instantiateClass(AlertaInactividad.class);
		ReflectionTestUtils.setField(alerta, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(alerta, "tipo", TipoAlerta.INACTIVIDAD);
		ReflectionTestUtils.setField(alerta, "semanaInicio", LocalDate.of(2026, 10, 26));
		ReflectionTestUtils.setField(alerta, "estado", estado);
		ReflectionTestUtils.setField(alerta, "creadaEn", clock.instant().minusSeconds(60));
		ReflectionTestUtils.setField(alerta, "vistaEn", vistaEn);
		ReflectionTestUtils.setField(alerta, "valor", 4);
		return alerta;
	}

	@Test
	void listarDevuelveLasAlertasDelAlumnoDelCoach() {
		when(alumnoRepository.findByIdAndCoachId(alumnoId, coachA)).thenReturn(Optional.of(mock(Alumno.class)));
		AlertaInactividad abierta = alerta(EstadoAlerta.ABIERTA, null);
		when(alertaRepository.findByAlumnoIdOrderBySemanaInicioDescCreadaEnDescTipoAsc(any(), any(Limit.class)))
				.thenReturn(List.of(abierta));

		List<AlertaResponse> alertas = service.listar(coachA, alumnoId);

		assertThat(alertas).singleElement().satisfies(a -> {
			assertThat(a.id()).isEqualTo(abierta.getId());
			assertThat(a.tipo()).isEqualTo(TipoAlerta.INACTIVIDAD);
			assertThat(a.estado()).isEqualTo(EstadoAlerta.ABIERTA);
			assertThat(a.valor()).isEqualTo(4);
		});
	}

	@Test
	void listarLasAlertasDeUnAlumnoDeOtroCoachResponde404SinConsultarAlertas() {
		when(alumnoRepository.findByIdAndCoachId(alumnoId, coachB)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.listar(coachB, alumnoId)).isInstanceOf(RecursoNoEncontradoException.class);
		verify(alertaRepository, never()).findByAlumnoIdOrderBySemanaInicioDescCreadaEnDescTipoAsc(any(), any());
	}

	@Test
	void marcarVistaPasaLaAlertaAVistaConElMomentoDelServidor() {
		AlertaInactividad abierta = alerta(EstadoAlerta.ABIERTA, null);
		AlertaInactividad vistaAhora = alerta(EstadoAlerta.VISTA, clock.instant());
		ReflectionTestUtils.setField(vistaAhora, "id", abierta.getId());
		when(alertaRepository.findByIdAndAlumnoIdAndAlumnoCoachId(abierta.getId(), alumnoId, coachA))
				.thenReturn(Optional.of(abierta));
		when(alertaRepository.marcarVistaSiAbierta(abierta.getId(), clock.instant())).thenReturn(1);
		when(alertaRepository.findById(abierta.getId())).thenReturn(Optional.of(vistaAhora));

		AlertaResponse respuesta = service.marcarVista(coachA, alumnoId, abierta.getId());

		verify(alertaRepository).marcarVistaSiAbierta(abierta.getId(), clock.instant());
		assertThat(respuesta.estado()).isEqualTo(EstadoAlerta.VISTA);
		assertThat(respuesta.vistaEn()).isEqualTo(clock.instant());
	}

	@Test
	void marcarVistaDosVecesEsIdempotenteYConservaElMomentoOriginal() {
		Instant antes = clock.instant().minusSeconds(3600);
		AlertaInactividad vista = alerta(EstadoAlerta.VISTA, antes);
		when(alertaRepository.findByIdAndAlumnoIdAndAlumnoCoachId(vista.getId(), alumnoId, coachA))
				.thenReturn(Optional.of(vista));
		when(alertaRepository.marcarVistaSiAbierta(any(), any())).thenReturn(0);
		when(alertaRepository.findById(vista.getId())).thenReturn(Optional.of(vista));

		AlertaResponse respuesta = service.marcarVista(coachA, alumnoId, vista.getId());

		assertThat(respuesta.estado()).isEqualTo(EstadoAlerta.VISTA);
		assertThat(respuesta.vistaEn()).isEqualTo(antes);
	}

	@Test
	void marcarVistaUnaAlertaDeOtroCoachOQueNoEsDeEseAlumnoResponde404() {
		UUID alertaId = UUID.randomUUID();
		when(alertaRepository.findByIdAndAlumnoIdAndAlumnoCoachId(alertaId, alumnoId, coachB))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.marcarVista(coachB, alumnoId, alertaId))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(alertaRepository, never()).marcarVistaSiAbierta(any(), any());
	}
}
