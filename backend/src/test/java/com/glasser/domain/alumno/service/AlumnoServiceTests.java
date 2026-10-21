package com.glasser.domain.alumno.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.dto.AltaAlumnoRequest;
import com.glasser.domain.alumno.dto.AltaAlumnoResponse;
import com.glasser.domain.alumno.dto.AlumnoResponse;
import com.glasser.domain.alumno.dto.EditarAlumnoRequest;
import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.entity.RestriccionAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.alumno.repository.RestriccionAlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.auth.repository.CoachRepository;
import com.glasser.domain.auth.repository.RefreshTokenRepository;
import com.glasser.domain.auth.repository.UsuarioRepository;
import com.glasser.shared.error.ConsentimientoYaAceptadoException;
import com.glasser.shared.error.EmailEnUsoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.TransicionDeEstadoInvalidaException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlumnoServiceTests {

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private RestriccionAlumnoRepository restriccionAlumnoRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private CoachRepository coachRepository;
	@Mock
	private RefreshTokenRepository refreshTokenRepository;
	@Mock
	private PasswordEncoder passwordEncoder;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC);

	private AlumnoService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenReturn("hash-provisorio");
		// Por defecto no hay restricción previa; cada test que la necesite la pisa.
		when(restriccionAlumnoRepository.findByAlumnoId(any())).thenReturn(Optional.empty());
		service = new AlumnoService(alumnoRepository, restriccionAlumnoRepository, usuarioRepository, coachRepository,
				refreshTokenRepository, passwordEncoder, clock);
	}

	private Usuario usuarioCoach() {
		Usuario usuario = new Usuario("coach@ejemplo.com", "hash-coach", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		return usuario;
	}

	private Coach coach() {
		Coach coach = new Coach(usuarioCoach());
		ReflectionTestUtils.setField(coach, "id", UUID.randomUUID());
		return coach;
	}

	private Usuario usuarioAlumno(String nombre, String email) {
		Usuario usuario = new Usuario(email, "hash-real", Rol.ALUMNO, nombre, clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		return usuario;
	}

	private Alumno alumno(Coach coach, Usuario usuario) {
		Alumno alumno = new Alumno(usuario, coach, clock.instant());
		ReflectionTestUtils.setField(alumno, "id", UUID.randomUUID());
		return alumno;
	}

	@Test
	void altaEInvitacionCreaElAlumnoInvitadoYDevuelveLaPasswordProvisoriaEnClaro() {
		Coach coach = coach();
		when(coachRepository.findById(coach.getId())).thenReturn(Optional.of(coach));
		when(usuarioRepository.findByEmail("juan@ejemplo.com")).thenReturn(Optional.empty());
		when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> {
			Usuario u = inv.getArgument(0);
			ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
			return u;
		});
		when(alumnoRepository.save(any(Alumno.class))).thenAnswer(inv -> {
			Alumno a = inv.getArgument(0);
			ReflectionTestUtils.setField(a, "id", UUID.randomUUID());
			return a;
		});

		AltaAlumnoResponse respuesta = service.altaEInvitacion(coach.getId(),
				new AltaAlumnoRequest(" Juan ", " juan@ejemplo.com ", " Hernia L4-L5 "));

		assertThat(respuesta.nombre()).isEqualTo("Juan");
		assertThat(respuesta.email()).isEqualTo("juan@ejemplo.com");
		assertThat(respuesta.estado()).isEqualTo(EstadoAlumno.INVITADO);
		assertThat(respuesta.passwordProvisoria()).isNotBlank().hasSize(16);

		ArgumentCaptor<Usuario> usuarioGuardado = ArgumentCaptor.forClass(Usuario.class);
		verify(usuarioRepository).saveAndFlush(usuarioGuardado.capture());
		assertThat(usuarioGuardado.getValue().getRol()).isEqualTo(Rol.ALUMNO);
		verify(passwordEncoder).encode(respuesta.passwordProvisoria());

		ArgumentCaptor<Alumno> alumnoGuardado = ArgumentCaptor.forClass(Alumno.class);
		verify(alumnoRepository).save(alumnoGuardado.capture());
		assertThat(alumnoGuardado.getValue().getCoach()).isEqualTo(coach);

		// Hallazgo ALTO 1: la restricción se persiste en su propia tabla, no en la fila del alumno.
		ArgumentCaptor<RestriccionAlumno> restriccionGuardada = ArgumentCaptor.forClass(RestriccionAlumno.class);
		verify(restriccionAlumnoRepository).save(restriccionGuardada.capture());
		assertThat(restriccionGuardada.getValue().getTexto()).isEqualTo("Hernia L4-L5");
		assertThat(restriccionGuardada.getValue().getAlumno()).isEqualTo(alumnoGuardado.getValue());
	}

	@Test
	void altaEInvitacionSinRestriccionesNoCreaFilaEnLaTablaDeRestricciones() {
		Coach coach = coach();
		when(coachRepository.findById(coach.getId())).thenReturn(Optional.of(coach));
		when(usuarioRepository.findByEmail("juan@ejemplo.com")).thenReturn(Optional.empty());
		when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> {
			Usuario u = inv.getArgument(0);
			ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
			return u;
		});
		when(alumnoRepository.save(any(Alumno.class))).thenAnswer(inv -> {
			Alumno a = inv.getArgument(0);
			ReflectionTestUtils.setField(a, "id", UUID.randomUUID());
			return a;
		});

		service.altaEInvitacion(coach.getId(), new AltaAlumnoRequest("Juan", "juan@ejemplo.com", null));

		verify(restriccionAlumnoRepository, never()).save(any());
	}

	@Test
	void altaEInvitacionConEmailExistenteLanzaEmailEnUso() {
		Coach coach = coach();
		when(coachRepository.findById(coach.getId())).thenReturn(Optional.of(coach));
		when(usuarioRepository.findByEmail("juan@ejemplo.com"))
				.thenReturn(Optional.of(usuarioAlumno("Juan", "juan@ejemplo.com")));

		assertThatThrownBy(() -> service.altaEInvitacion(coach.getId(),
				new AltaAlumnoRequest("Juan", "juan@ejemplo.com", null)))
				.isInstanceOf(EmailEnUsoException.class);
		verify(alumnoRepository, never()).save(any());
	}

	@Test
	void altaEInvitacionTraduceLaViolacionDelUniqueDeEmailAEmailEnUso() {
		Coach coach = coach();
		when(coachRepository.findById(coach.getId())).thenReturn(Optional.of(coach));
		when(usuarioRepository.findByEmail(anyString())).thenReturn(Optional.empty());
		ConstraintViolationException violacionDeEmail = new ConstraintViolationException("duplicado",
				new SQLException("duplicate key value violates unique constraint"), "usuario_email_key");
		when(usuarioRepository.saveAndFlush(any()))
				.thenThrow(new DataIntegrityViolationException("uq", violacionDeEmail));

		assertThatThrownBy(() -> service.altaEInvitacion(coach.getId(),
				new AltaAlumnoRequest("Juan", "juan@ejemplo.com", null)))
				.isInstanceOf(EmailEnUsoException.class);
		verify(alumnoRepository, never()).save(any());
	}

	@Test
	void altaEInvitacionConCoachInexistenteLanzaNoEncontrado() {
		UUID coachId = UUID.randomUUID();
		when(coachRepository.findById(coachId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.altaEInvitacion(coachId,
				new AltaAlumnoRequest("Juan", "juan@ejemplo.com", null)))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void listarDevuelveLosAlumnosDelCoach() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findAllByCoachId(coach.getId())).thenReturn(java.util.List.of(alumno));

		var respuesta = service.listar(coach.getId());

		assertThat(respuesta).hasSize(1);
		assertThat(respuesta.get(0).id()).isEqualTo(alumno.getId());
	}

	@Test
	void detalleDevuelveElAlumnoDelCoach() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		AlumnoResponse respuesta = service.detalle(coach.getId(), alumno.getId());

		assertThat(respuesta.id()).isEqualTo(alumno.getId());
		assertThat(respuesta.nombre()).isEqualTo("Juan");
	}

	@Test
	void detalleDeUnAlumnoDeOtroCoachResponde404() {
		UUID coachAId = UUID.randomUUID();
		UUID alumnoDeOtroCoachId = UUID.randomUUID();
		when(alumnoRepository.findByIdAndCoachId(alumnoDeOtroCoachId, coachAId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.detalle(coachAId, alumnoDeOtroCoachId))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void detalleNoExponeLasRestriccionesDeSaludSinConsentimientoAunqueYaEstenCargadas() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(restriccionAlumnoRepository.findByAlumnoId(alumno.getId()))
				.thenReturn(Optional.of(new RestriccionAlumno(alumno, "Hernia L4-L5", clock.instant())));

		AlumnoResponse respuesta = service.detalle(coach.getId(), alumno.getId());

		assertThat(respuesta.consentimientoEn()).isNull();
		assertThat(respuesta.restriccionesSalud()).isNull();
	}

	@Test
	void detalleExponeLasRestriccionesDeSaludUnaVezQueHayConsentimiento() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "consentimientoEn", clock.instant());
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(restriccionAlumnoRepository.findByAlumnoId(alumno.getId()))
				.thenReturn(Optional.of(new RestriccionAlumno(alumno, "Hernia L4-L5", clock.instant())));

		AlumnoResponse respuesta = service.detalle(coach.getId(), alumno.getId());

		assertThat(respuesta.restriccionesSalud()).isEqualTo("Hernia L4-L5");
	}

	@Test
	void editarGuardaLasRestriccionesEnLaTablaSeparadaPeroNoLasExponeSinConsentimiento() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		AlumnoResponse respuesta = service.editar(coach.getId(), alumno.getId(),
				new EditarAlumnoRequest(" Rodilla derecha "));

		assertThat(respuesta.restriccionesSalud()).isNull();
		ArgumentCaptor<RestriccionAlumno> captor = ArgumentCaptor.forClass(RestriccionAlumno.class);
		verify(restriccionAlumnoRepository).save(captor.capture());
		assertThat(captor.getValue().getTexto()).isEqualTo("Rodilla derecha");
		assertThat(captor.getValue().getAlumno()).isEqualTo(alumno);
	}

	@Test
	void editarActualizaElTextoDeUnaRestriccionExistenteEnVezDeDuplicarLaFila() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		RestriccionAlumno existente = new RestriccionAlumno(alumno, "Rodilla derecha", clock.instant());
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(restriccionAlumnoRepository.findByAlumnoId(alumno.getId())).thenReturn(Optional.of(existente));

		service.editar(coach.getId(), alumno.getId(), new EditarAlumnoRequest("Hombro izquierdo"));

		assertThat(existente.getTexto()).isEqualTo("Hombro izquierdo");
		verify(restriccionAlumnoRepository, never()).save(any());
	}

	@Test
	void editarConRestriccionesVaciasLasBorraDeLaTablaSeparada() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		RestriccionAlumno existente = new RestriccionAlumno(alumno, "Rodilla derecha", clock.instant());
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(restriccionAlumnoRepository.findByAlumnoId(alumno.getId())).thenReturn(Optional.of(existente));

		AlumnoResponse respuesta = service.editar(coach.getId(), alumno.getId(), new EditarAlumnoRequest("  "));

		assertThat(respuesta.restriccionesSalud()).isNull();
		verify(restriccionAlumnoRepository).delete(existente);
	}

	@Test
	void editarUnAlumnoDeOtroCoachResponde404() {
		UUID coachAId = UUID.randomUUID();
		UUID alumnoDeOtroCoachId = UUID.randomUUID();
		when(alumnoRepository.findByIdAndCoachId(alumnoDeOtroCoachId, coachAId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.editar(coachAId, alumnoDeOtroCoachId, new EditarAlumnoRequest("algo")))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void pausarCambiaElEstadoDelAlumnoAPausado() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		AlumnoResponse respuesta = service.pausar(coach.getId(), alumno.getId());

		assertThat(respuesta.estado()).isEqualTo(EstadoAlumno.PAUSADO);
	}

	@Test
	void pausarUnAlumnoDeOtroCoachResponde404() {
		UUID coachAId = UUID.randomUUID();
		UUID alumnoDeOtroCoachId = UUID.randomUUID();
		when(alumnoRepository.findByIdAndCoachId(alumnoDeOtroCoachId, coachAId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.pausar(coachAId, alumnoDeOtroCoachId))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	/** Hallazgo MEDIO 1: pausar solo es válido desde ACTIVO. Un alumno recién invitado no se puede pausar. */
	@Test
	void pausarUnAlumnoInvitadoSinConsentimientoLanzaTransicionInvalida() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.pausar(coach.getId(), alumno.getId()))
				.isInstanceOf(TransicionDeEstadoInvalidaException.class);
		assertThat(alumno.getEstado()).isEqualTo(EstadoAlumno.INVITADO);
	}

	/** Hallazgo MEDIO 1: pausar un alumno ya dado de BAJA no lo "revive". */
	@Test
	void pausarUnAlumnoDadoDeBajaLanzaTransicionInvalida() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.pausar(coach.getId(), alumno.getId()))
				.isInstanceOf(TransicionDeEstadoInvalidaException.class);
	}

	@Test
	void reactivarCambiaElEstadoDelAlumnoAActivo() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.PAUSADO);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		AlumnoResponse respuesta = service.reactivar(coach.getId(), alumno.getId());

		assertThat(respuesta.estado()).isEqualTo(EstadoAlumno.ACTIVO);
	}

	@Test
	void reactivarUnAlumnoDeOtroCoachResponde404() {
		UUID coachAId = UUID.randomUUID();
		UUID alumnoDeOtroCoachId = UUID.randomUUID();
		when(alumnoRepository.findByIdAndCoachId(alumnoDeOtroCoachId, coachAId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.reactivar(coachAId, alumnoDeOtroCoachId))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	/** Hallazgo MEDIO 1: no se puede reactivar un alumno que nunca estuvo pausado. */
	@Test
	void reactivarUnAlumnoInvitadoLanzaTransicionInvalida() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.reactivar(coach.getId(), alumno.getId()))
				.isInstanceOf(TransicionDeEstadoInvalidaException.class);
	}

	/** Hallazgo MEDIO 1: no se puede "reactivar" un alumno que ya está ACTIVO. */
	@Test
	void reactivarUnAlumnoYaActivoLanzaTransicionInvalida() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.reactivar(coach.getId(), alumno.getId()))
				.isInstanceOf(TransicionDeEstadoInvalidaException.class);
	}

	@Test
	void bajaEsUnaBajaLogicaQueCambiaElEstadoABajaSinBorrarLaFila() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		service.baja(coach.getId(), alumno.getId());

		assertThat(alumno.getEstado()).isEqualTo(EstadoAlumno.BAJA);
		verify(alumnoRepository, never()).delete(any());
		verify(alumnoRepository, never()).deleteById(any());
	}

	@Test
	void bajaDeUnAlumnoDeOtroCoachResponde404() {
		UUID coachAId = UUID.randomUUID();
		UUID alumnoDeOtroCoachId = UUID.randomUUID();
		when(alumnoRepository.findByIdAndCoachId(alumnoDeOtroCoachId, coachAId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.baja(coachAId, alumnoDeOtroCoachId))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	/** Hallazgo MEDIO 1: dar de baja a un alumno ya dado de baja es un no-op silencioso; se rechaza explícito. */
	@Test
	void bajaDeUnAlumnoYaDadoDeBajaLanzaTransicionInvalida() {
		Coach coach = coach();
		Alumno alumno = alumno(coach, usuarioAlumno("Juan", "juan@ejemplo.com"));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.baja(coach.getId(), alumno.getId()))
				.isInstanceOf(TransicionDeEstadoInvalidaException.class);
		verify(refreshTokenRepository, never()).revocarTodosDelUsuario(any(), any());
	}

	/**
	 * Hallazgo MEDIO 2: dar de baja revoca la sesión del alumno, no solo cambia su estado. Sin esto,
	 * un alumno dado de baja podía seguir renovando el access token indefinidamente.
	 */
	@Test
	void bajaRevocaTodosLosRefreshTokensDelUsuarioAsociado() {
		Coach coach = coach();
		Usuario usuarioDelAlumno = usuarioAlumno("Juan", "juan@ejemplo.com");
		Alumno alumno = alumno(coach, usuarioDelAlumno);
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));

		service.baja(coach.getId(), alumno.getId());

		verify(refreshTokenRepository).revocarTodosDelUsuario(usuarioDelAlumno.getId(), clock.instant());
	}

	@Test
	void aceptarConsentimientoDesdeInvitadoLoPasaAActivoYRegistraElMomentoConUnUpdateCondicional() {
		Alumno alumno = alumno(coach(), usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		// Simula lo que hace el UPDATE condicional en la base: marca el momento y pasa a ACTIVO.
		when(alumnoRepository.marcarConsentimientoAceptado(eq(alumno.getId()), eq(clock.instant())))
				.thenAnswer(invocacion -> {
					ReflectionTestUtils.setField(alumno, "consentimientoEn", clock.instant());
					ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
					return 1;
				});

		AlumnoResponse respuesta = service.aceptarConsentimiento(alumno.getId());

		assertThat(respuesta.estado()).isEqualTo(EstadoAlumno.ACTIVO);
		assertThat(respuesta.consentimientoEn()).isEqualTo(clock.instant());
	}

	/**
	 * Hallazgo ALTO 2: la inmutabilidad no depende de un if en el service. El repository devuelve 0
	 * filas afectadas tanto si ya había consentimiento como si dos requests concurrentes (reintentos
	 * del outbox) corrieron la carrera y perdieron contra el UPDATE condicional de la base; en
	 * cualquiera de los dos casos el service tiene que responder 409, nunca pisar el valor.
	 */
	@Test
	void aceptarConsentimientoConElUpdateCondicionalEnCeroFilasLanza409PorConsentimientoYaAceptadoOCarrera() {
		Alumno alumno = alumno(coach(), usuarioAlumno("Juan", "juan@ejemplo.com"));
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.marcarConsentimientoAceptado(eq(alumno.getId()), any())).thenReturn(0);

		assertThatThrownBy(() -> service.aceptarConsentimiento(alumno.getId()))
				.isInstanceOf(ConsentimientoYaAceptadoException.class);
	}

	@Test
	void aceptarConsentimientoConAlumnoInexistenteLanzaNoEncontrado() {
		UUID id = UUID.randomUUID();
		when(alumnoRepository.findById(id)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.aceptarConsentimiento(id)).isInstanceOf(RecursoNoEncontradoException.class);
		verify(alumnoRepository, never()).marcarConsentimientoAceptado(any(), any());
	}
}
