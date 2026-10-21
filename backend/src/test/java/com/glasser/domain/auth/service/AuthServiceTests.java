package com.glasser.domain.auth.service;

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

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.dto.AuthResponse;
import com.glasser.domain.auth.dto.LoginRequest;
import com.glasser.domain.auth.dto.RefreshRequest;
import com.glasser.domain.auth.dto.RegistroCoachRequest;
import com.glasser.domain.auth.dto.UsuarioResponse;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.auth.repository.CoachRepository;
import com.glasser.domain.auth.repository.UsuarioRepository;
import com.glasser.shared.error.CredencialesInvalidasException;
import com.glasser.shared.error.EmailEnUsoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.SesionInvalidaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.hibernate.exception.ConstraintViolationException;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTests {

	private static final String HASH_FICTICIO = "hash-ficticio";

	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private CoachRepository coachRepository;
	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private PasswordEncoder passwordEncoder;
	@Mock
	private AccessTokenService accessTokenService;
	@Mock
	private RefreshTokenService refreshTokenService;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC);

	private AuthService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenReturn(HASH_FICTICIO);
		service = new AuthService(usuarioRepository, coachRepository, alumnoRepository, passwordEncoder,
				accessTokenService, refreshTokenService, clock);
		when(accessTokenService.emitir(any(), any(), any())).thenReturn("access");
		when(accessTokenService.segundosDeVida()).thenReturn(900L);
		when(refreshTokenService.emitir(any())).thenReturn("refresh");
	}

	private Usuario usuario(Rol rol) {
		Usuario usuario = new Usuario("ana@ejemplo.com", "hash-real", rol, "Ana", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		return usuario;
	}

	private Coach coachDe(Usuario usuario) {
		Coach coach = new Coach(usuario);
		ReflectionTestUtils.setField(coach, "id", UUID.randomUUID());
		return coach;
	}

	private Alumno alumnoDe(Usuario usuario, Coach coach) {
		Alumno alumno = new Alumno(usuario, coach, clock.instant());
		ReflectionTestUtils.setField(alumno, "id", UUID.randomUUID());
		return alumno;
	}

	@Test
	void registrarCoachCreaUsuarioConRolCoachYSuCoach() {
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.empty());
		when(passwordEncoder.encode("contraseña-segura")).thenReturn("hash-nuevo");
		when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> {
			Usuario u = inv.getArgument(0);
			ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
			return u;
		});
		when(coachRepository.save(any(Coach.class))).thenAnswer(inv -> {
			Coach c = inv.getArgument(0);
			ReflectionTestUtils.setField(c, "id", UUID.randomUUID());
			return c;
		});

		AuthResponse respuesta = service.registrarCoach(
				new RegistroCoachRequest(" Ana ", " ana@ejemplo.com ", "contraseña-segura"));

		ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
		verify(usuarioRepository).saveAndFlush(guardado.capture());
		assertThat(guardado.getValue().getRol()).isEqualTo(Rol.COACH);
		assertThat(guardado.getValue().getPasswordHash()).isEqualTo("hash-nuevo");
		assertThat(guardado.getValue().getNombre()).isEqualTo("Ana");
		assertThat(respuesta.accessToken()).isEqualTo("access");
		assertThat(respuesta.refreshToken()).isEqualTo("refresh");
		assertThat(respuesta.usuario().rol()).isEqualTo(Rol.COACH);
		assertThat(respuesta.usuario().coachId()).isNotNull();
	}

	@Test
	void registrarCoachConEmailExistenteLanzaEmailEnUso() {
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario(Rol.COACH)));

		assertThatThrownBy(() -> service.registrarCoach(
				new RegistroCoachRequest("Ana", "ana@ejemplo.com", "contraseña-segura")))
				.isInstanceOf(EmailEnUsoException.class);
		verify(usuarioRepository, never()).saveAndFlush(any());
	}

	@Test
	void registrarCoachTraduceLaViolacionDelUniqueDeEmailAEmailEnUso() {
		when(usuarioRepository.findByEmail(anyString())).thenReturn(Optional.empty());
		ConstraintViolationException violacionDeEmail = new ConstraintViolationException("duplicado",
				new SQLException("duplicate key value violates unique constraint"), "usuario_email_key");
		when(usuarioRepository.saveAndFlush(any()))
				.thenThrow(new DataIntegrityViolationException("uq", violacionDeEmail));

		assertThatThrownBy(() -> service.registrarCoach(
				new RegistroCoachRequest("Ana", "ana@ejemplo.com", "contraseña-segura")))
				.isInstanceOf(EmailEnUsoException.class);
		verify(coachRepository, never()).save(any());
	}

	@Test
	void registrarCoachPropagaUnaViolacionDeIntegridadQueNoEsElUniqueDeEmail() {
		when(usuarioRepository.findByEmail(anyString())).thenReturn(Optional.empty());
		ConstraintViolationException otraViolacion = new ConstraintViolationException("otra",
				new SQLException("otro error de integridad"), "otra_constraint_que_no_es_email");
		DataIntegrityViolationException excepcionOriginal = new DataIntegrityViolationException("otra", otraViolacion);
		when(usuarioRepository.saveAndFlush(any())).thenThrow(excepcionOriginal);

		assertThatThrownBy(() -> service.registrarCoach(
				new RegistroCoachRequest("Ana", "ana@ejemplo.com", "contraseña-segura")))
				.isSameAs(excepcionOriginal);
		verify(coachRepository, never()).save(any());
	}

	@Test
	void loginConCredencialesCorrectasDevuelveTokensYElCoachId() {
		Usuario usuario = usuario(Rol.COACH);
		Coach coach = coachDe(usuario);
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario));
		when(passwordEncoder.matches("contraseña-segura", "hash-real")).thenReturn(true);
		when(coachRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(coach));

		AuthResponse respuesta = service.login(new LoginRequest("ana@ejemplo.com", "contraseña-segura"));

		assertThat(respuesta.usuario().id()).isEqualTo(usuario.getId());
		assertThat(respuesta.usuario().coachId()).isEqualTo(coach.getId());
		assertThat(respuesta.usuario().alumnoId()).isNull();
		verify(accessTokenService).emitir(usuario, coach.getId(), null);
	}

	@Test
	void loginDeUnAlumnoDevuelveElAlumnoIdYNoElCoachId() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Coach coachDelAlumno = coachDe(usuario(Rol.COACH));
		Alumno alumno = alumnoDe(usuario, coachDelAlumno);
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario));
		when(passwordEncoder.matches("contraseña-segura", "hash-real")).thenReturn(true);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		AuthResponse respuesta = service.login(new LoginRequest("ana@ejemplo.com", "contraseña-segura"));

		assertThat(respuesta.usuario().alumnoId()).isEqualTo(alumno.getId());
		assertThat(respuesta.usuario().coachId()).isNull();
		verify(accessTokenService).emitir(usuario, null, alumno.getId());
	}

	@Test
	void loginConEmailInexistenteComparaContraElHashFicticioYLanzaElMismoError() {
		when(usuarioRepository.findByEmail("nadie@ejemplo.com")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.login(new LoginRequest("nadie@ejemplo.com", "contraseña-segura")))
				.isInstanceOf(CredencialesInvalidasException.class);
		verify(passwordEncoder).matches("contraseña-segura", HASH_FICTICIO);
	}

	@Test
	void loginConContraseñaErroneaLanzaElMismoError() {
		Usuario usuario = usuario(Rol.COACH);
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario));
		when(passwordEncoder.matches("otra-contraseña", "hash-real")).thenReturn(false);

		assertThatThrownBy(() -> service.login(new LoginRequest("ana@ejemplo.com", "otra-contraseña")))
				.isInstanceOf(CredencialesInvalidasException.class)
				.hasMessage(CredencialesInvalidasException.MENSAJE);
		verify(refreshTokenService, never()).emitir(any());
	}

	/**
	 * Hallazgo MEDIO 2 / D-26: un alumno dado de baja no puede loguearse, aunque la contraseña sea
	 * correcta. El error es el mismo genérico de siempre: no revela que la cuenta existe pero está
	 * dada de baja.
	 */
	@Test
	void loginDeUnAlumnoDadoDeBajaLanzaCredencialesInvalidasYNoEmiteTokens() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario));
		when(passwordEncoder.matches("contraseña-segura", "hash-real")).thenReturn(true);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.login(new LoginRequest("ana@ejemplo.com", "contraseña-segura")))
				.isInstanceOf(CredencialesInvalidasException.class)
				.hasMessage(CredencialesInvalidasException.MENSAJE);
		verify(accessTokenService, never()).emitir(any(), any(), any());
		verify(refreshTokenService, never()).emitir(any());
	}

	/**
	 * D-26, test de regresión explícito: pausar es una restricción temporal, no un bloqueo de acceso.
	 * Un alumno PAUSADO tiene que poder seguir logueándose con normalidad.
	 */
	@Test
	void loginDeUnAlumnoPausadoSiguePudiendoLoguearse() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.PAUSADO);
		when(usuarioRepository.findByEmail("ana@ejemplo.com")).thenReturn(Optional.of(usuario));
		when(passwordEncoder.matches("contraseña-segura", "hash-real")).thenReturn(true);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		AuthResponse respuesta = service.login(new LoginRequest("ana@ejemplo.com", "contraseña-segura"));

		assertThat(respuesta.usuario().alumnoId()).isEqualTo(alumno.getId());
		verify(accessTokenService).emitir(usuario, null, alumno.getId());
	}

	/** Hallazgo MEDIO 2 / D-26: tampoco puede renovar la sesión con el refresh token. */
	@Test
	void refreshDeUnAlumnoDadoDeBajaLanzaSesionInvalidaYNoEmiteTokens() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);
		when(refreshTokenService.rotar("viejo")).thenReturn(usuario);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		assertThatThrownBy(() -> service.refresh(new RefreshRequest("viejo")))
				.isInstanceOf(SesionInvalidaException.class);
		verify(accessTokenService, never()).emitir(any(), any(), any());
		verify(refreshTokenService, never()).emitir(any());
	}

	/** D-26, test de regresión explícito: un alumno PAUSADO sigue pudiendo renovar su sesión. */
	@Test
	void refreshDeUnAlumnoPausadoSigueFuncionando() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.PAUSADO);
		when(refreshTokenService.rotar("viejo")).thenReturn(usuario);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		AuthResponse respuesta = service.refresh(new RefreshRequest("viejo"));

		assertThat(respuesta.usuario().alumnoId()).isEqualTo(alumno.getId());
		verify(accessTokenService).emitir(usuario, null, alumno.getId());
	}

	@Test
	void refreshRotaElTokenYEmiteUnParNuevo() {
		Usuario usuario = usuario(Rol.COACH);
		when(refreshTokenService.rotar("viejo")).thenReturn(usuario);
		when(coachRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(coachDe(usuario)));

		AuthResponse respuesta = service.refresh(new RefreshRequest("viejo"));

		verify(refreshTokenService).rotar("viejo");
		verify(refreshTokenService).emitir(usuario);
		assertThat(respuesta.refreshToken()).isEqualTo("refresh");
		assertThat(respuesta.usuario().alumnoId()).isNull();
	}

	@Test
	void refreshDeUnAlumnoIncluyeElAlumnoIdEnElTokenNuevo() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		when(refreshTokenService.rotar("viejo")).thenReturn(usuario);
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		AuthResponse respuesta = service.refresh(new RefreshRequest("viejo"));

		assertThat(respuesta.usuario().alumnoId()).isEqualTo(alumno.getId());
		verify(accessTokenService).emitir(usuario, null, alumno.getId());
	}

	@Test
	void refreshConTokenInvalidoPropagaSesionInvalidaYNoEmiteNada() {
		when(refreshTokenService.rotar("malo")).thenThrow(new SesionInvalidaException());

		assertThatThrownBy(() -> service.refresh(new RefreshRequest("malo")))
				.isInstanceOf(SesionInvalidaException.class);
		verify(accessTokenService, never()).emitir(any(), any(), any());
		verify(refreshTokenService, never()).emitir(any());
	}

	@Test
	void meDevuelveElUsuarioDelIdDelToken() {
		Usuario usuario = usuario(Rol.COACH);
		Coach coach = coachDe(usuario);
		when(usuarioRepository.findById(usuario.getId())).thenReturn(Optional.of(usuario));
		when(coachRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(coach));

		UsuarioResponse respuesta = service.me(usuario.getId());

		assertThat(respuesta.email()).isEqualTo("ana@ejemplo.com");
		assertThat(respuesta.rol()).isEqualTo(Rol.COACH);
		assertThat(respuesta.coachId()).isEqualTo(coach.getId());
		assertThat(respuesta.alumnoId()).isNull();
	}

	@Test
	void meDeUnAlumnoDevuelveElAlumnoId() {
		Usuario usuario = usuario(Rol.ALUMNO);
		Alumno alumno = alumnoDe(usuario, coachDe(usuario(Rol.COACH)));
		when(usuarioRepository.findById(usuario.getId())).thenReturn(Optional.of(usuario));
		when(alumnoRepository.findByUsuarioId(usuario.getId())).thenReturn(Optional.of(alumno));

		UsuarioResponse respuesta = service.me(usuario.getId());

		assertThat(respuesta.alumnoId()).isEqualTo(alumno.getId());
		assertThat(respuesta.coachId()).isNull();
	}

	@Test
	void meConUsuarioInexistenteLanzaNoEncontrado() {
		UUID id = UUID.randomUUID();
		when(usuarioRepository.findById(eq(id))).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.me(id)).isInstanceOf(RecursoNoEncontradoException.class);
	}
}
