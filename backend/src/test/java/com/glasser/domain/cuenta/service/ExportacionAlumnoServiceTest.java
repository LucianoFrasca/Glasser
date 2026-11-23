package com.glasser.domain.cuenta.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.entity.RestriccionAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.alumno.repository.RestriccionAlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.cuenta.dto.AlumnoExportado;
import com.glasser.domain.cuenta.dto.ExportacionAlumnoResponse;
import com.glasser.domain.cuenta.dto.RegistroComidaExportado;
import com.glasser.domain.cuenta.repository.DatosDelAlumnoRepository;
import com.glasser.domain.cuenta.repository.LineaDeAlimento;
import com.glasser.domain.cuenta.repository.RegistroComidaGuardado;
import com.glasser.shared.error.RecursoNoEncontradoException;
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
class ExportacionAlumnoServiceTest {

	private static final LocalDate FECHA = LocalDate.of(2026, 10, 30);

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private RestriccionAlumnoRepository restriccionRepository;
	@Mock
	private DatosDelAlumnoRepository datosRepository;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC);

	private ExportacionAlumnoService service;
	private Alumno alumno;

	@BeforeEach
	void setUp() {
		service = new ExportacionAlumnoService(alumnoRepository, restriccionRepository, datosRepository, clock);
		alumno = alumno(EstadoAlumno.ACTIVO);
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(restriccionRepository.findByAlumnoId(alumno.getId())).thenReturn(Optional.empty());
		when(datosRepository.rutina(alumno.getId())).thenReturn(Optional.empty());
		when(datosRepository.plan(alumno.getId())).thenReturn(Optional.empty());
		when(datosRepository.entrenamientos(alumno.getId())).thenReturn(List.of());
		when(datosRepository.registrosDeComida(alumno.getId())).thenReturn(List.of());
		when(datosRepository.alimentosDeRegistros(alumno.getId())).thenReturn(Map.of());
		when(datosRepository.pesos(alumno.getId())).thenReturn(List.of());
		when(datosRepository.archivosDeFotos(alumno.getId())).thenReturn(List.of());
		when(datosRepository.eventosDeActividad(alumno.getId())).thenReturn(List.of());
		when(datosRepository.alertas(alumno.getId())).thenReturn(List.of());
		when(datosRepository.resumenesSemanales(alumno.getId())).thenReturn(List.of());
	}

	@Test
	void exportaLosDatosDeCuentaDelAlumnoDelParametroConSuConsentimientoYSuRestriccion() {
		Instant consentimiento = Instant.parse("2026-09-01T10:00:00Z");
		ReflectionTestUtils.setField(alumno, "consentimientoEn", consentimiento);
		when(restriccionRepository.findByAlumnoId(alumno.getId()))
				.thenReturn(Optional.of(new RestriccionAlumno(alumno, "Lesión de rodilla", clock.instant())));

		ExportacionAlumnoResponse respuesta = service.exportar(alumno.getId());

		assertThat(respuesta.generadoEn()).isEqualTo(clock.instant());
		assertThat(respuesta.alumno().nombre()).isEqualTo("Juan");
		assertThat(respuesta.alumno().email()).isEqualTo("juan@ejemplo.com");
		assertThat(respuesta.alumno().consentimientoEn()).isEqualTo(consentimiento);
		assertThat(respuesta.restriccionSalud().texto()).isEqualTo("Lesión de rodilla");
		assertThat(respuesta.rutina()).isNull();
		assertThat(respuesta.planAlimentacion()).isNull();
		verify(datosRepository).pesos(alumno.getId());
	}

	@Test
	void exportarSinConsentimientoFuncionaYDejaLaFechaEnNull() {
		ExportacionAlumnoResponse respuesta = service.exportar(alumno.getId());

		assertThat(respuesta.alumno().consentimientoEn()).isNull();
	}

	@Test
	void alumnoInexistenteResponde404() {
		UUID otroId = UUID.randomUUID();
		when(alumnoRepository.findById(otroId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.exportar(otroId)).isInstanceOf(RecursoNoEncontradoException.class);
		verify(datosRepository, never()).pesos(otroId);
	}

	@Test
	void alumnoEnBajaResponde404() {
		Alumno enBaja = alumno(EstadoAlumno.BAJA);
		when(alumnoRepository.findById(enBaja.getId())).thenReturn(Optional.of(enBaja));

		assertThatThrownBy(() -> service.exportar(enBaja.getId())).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void unaComidaLibreExportaLosMacrosEnNullYNoEnCero() {
		UUID registroId = UUID.randomUUID();
		when(datosRepository.registrosDeComida(alumno.getId()))
				.thenReturn(List.of(new RegistroComidaGuardado(registroId, FECHA, "Cena", "LIBRE", "Pizza")));

		RegistroComidaExportado registro = service.exportar(alumno.getId()).registrosComida().get(0);

		assertThat(registro.modalidad()).isEqualTo("LIBRE");
		assertThat(registro.descripcionLibre()).isEqualTo("Pizza");
		assertThat(registro.macros()).isNull();
		assertThat(registro.alimentos()).isEmpty();
	}

	@Test
	void losMacrosDeUnRegistroSonCantidadPorMacrosDeLaPorcionYSeSuman() {
		UUID registroId = UUID.randomUUID();
		when(datosRepository.registrosDeComida(alumno.getId()))
				.thenReturn(List.of(new RegistroComidaGuardado(registroId, FECHA, "Almuerzo", "EDITADO", null)));
		when(datosRepository.alimentosDeRegistros(alumno.getId())).thenReturn(Map.of(registroId, List.of(
				new LineaDeAlimento("Arroz", "100 g", new BigDecimal("1.50"), new BigDecimal("130.00"),
						new BigDecimal("2.70"), new BigDecimal("28.00"), new BigDecimal("0.30")),
				new LineaDeAlimento("Pollo", "100 g", new BigDecimal("2.00"), new BigDecimal("165.00"),
						new BigDecimal("31.00"), new BigDecimal("0.00"), new BigDecimal("3.60")))));

		RegistroComidaExportado registro = service.exportar(alumno.getId()).registrosComida().get(0);

		assertThat(registro.descripcionLibre()).isNull();
		assertThat(registro.alimentos().get(0).macros().kcal()).isEqualByComparingTo("195.00");
		assertThat(registro.macros().kcal()).isEqualByComparingTo("525.00");
		assertThat(registro.macros().proteinas()).isEqualByComparingTo("66.05");
		assertThat(registro.macros().carbohidratos()).isEqualByComparingTo("42.00");
		assertThat(registro.macros().grasas()).isEqualByComparingTo("7.65");
	}

	@Test
	void lasFotosSeExportanSoloComoNombresDeArchivo() {
		UUID archivo = UUID.randomUUID();
		when(datosRepository.archivosDeFotos(alumno.getId())).thenReturn(List.of(archivo));

		ExportacionAlumnoResponse respuesta = service.exportar(alumno.getId());

		assertThat(respuesta.fotosProgreso()).containsExactly(archivo);
	}

	@Test
	void laExportacionNoTieneCamposDeContrasenaNiDeTokens() {
		String nombres = String.join(",", Arrays.stream(ExportacionAlumnoResponse.class.getRecordComponents())
				.map(c -> c.getName().toLowerCase()).toList())
				+ String.join(",", Arrays.stream(AlumnoExportado.class.getRecordComponents())
						.map(c -> c.getName().toLowerCase()).toList());

		assertThat(nombres).doesNotContain("password", "hash", "token");
	}

	private Alumno alumno(EstadoAlumno estado) {
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuarioCoach, "id", UUID.randomUUID());
		Coach coach = new Coach(usuarioCoach);
		ReflectionTestUtils.setField(coach, "id", UUID.randomUUID());
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash-secreto", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Alumno nuevo = new Alumno(usuario, coach, clock.instant());
		ReflectionTestUtils.setField(nuevo, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(nuevo, "estado", estado);
		return nuevo;
	}
}
