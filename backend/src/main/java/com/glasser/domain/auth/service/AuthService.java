package com.glasser.domain.auth.service;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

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
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	/** Nombre que Postgres le da por defecto al UNIQUE de {@code usuario.email} (sin nombre explícito). */
	private static final String CONSTRAINT_EMAIL_UNICO = "usuario_email_key";

	private final UsuarioRepository usuarioRepository;
	private final CoachRepository coachRepository;
	private final AlumnoRepository alumnoRepository;
	private final PasswordEncoder passwordEncoder;
	private final AccessTokenService accessTokenService;
	private final RefreshTokenService refreshTokenService;
	private final Clock clock;

	/**
	 * Hash de una contraseña que nadie tiene. Cuando el email no existe se compara contra este hash
	 * para que el login tarde lo mismo y no permita descubrir qué cuentas existen por el tiempo.
	 */
	private final String hashFicticio;

	public AuthService(UsuarioRepository usuarioRepository, CoachRepository coachRepository,
			AlumnoRepository alumnoRepository, PasswordEncoder passwordEncoder,
			AccessTokenService accessTokenService, RefreshTokenService refreshTokenService, Clock clock) {
		this.usuarioRepository = usuarioRepository;
		this.coachRepository = coachRepository;
		this.alumnoRepository = alumnoRepository;
		this.passwordEncoder = passwordEncoder;
		this.accessTokenService = accessTokenService;
		this.refreshTokenService = refreshTokenService;
		this.clock = clock;
		this.hashFicticio = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	/** Crea el usuario con rol COACH (fijo, no viene del request) y su coach, y abre la sesión. */
	@Transactional
	public AuthResponse registrarCoach(RegistroCoachRequest request) {
		String email = request.email().trim();
		if (usuarioRepository.findByEmail(email).isPresent()) {
			throw new EmailEnUsoException();
		}
		Usuario usuario = new Usuario(email, passwordEncoder.encode(request.password()), Rol.COACH,
				request.nombre().trim(), clock.instant());
		try {
			usuarioRepository.saveAndFlush(usuario);
		}
		catch (DataIntegrityViolationException e) {
			// Dos registros simultáneos con el mismo email: el UNIQUE de la base desempata.
			// Cualquier otra violación (por ejemplo un dato con caracteres que la base rechaza)
			// no es "email en uso" y se deja propagar como error interno real.
			if (!esViolacionDelUniqueDeEmail(e)) {
				throw e;
			}
			throw new EmailEnUsoException();
		}
		Coach coach = coachRepository.save(new Coach(usuario));
		return abrirSesion(usuario, coach.getId(), null);
	}

	private static boolean esViolacionDelUniqueDeEmail(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve
				&& CONSTRAINT_EMAIL_UNICO.equals(cve.getConstraintName());
	}

	@Transactional
	public AuthResponse login(LoginRequest request) {
		Usuario usuario = usuarioRepository.findByEmail(request.email().trim()).orElse(null);
		String hash = usuario != null ? usuario.getPasswordHash() : hashFicticio;
		boolean coincide = passwordEncoder.matches(request.password(), hash);
		if (usuario == null || !coincide) {
			throw new CredencialesInvalidasException();
		}
		Alumno alumno = alumnoDe(usuario).orElse(null);
		rechazarSiDadoDeBaja(alumno, CredencialesInvalidasException::new);
		return abrirSesion(usuario, coachIdDe(usuario), idDe(alumno));
	}

	/**
	 * Rota el refresh token: revoca el usado y emite un par nuevo. Si el token ya estaba revocado se
	 * revocan todos los del usuario. {@code noRollbackFor}: las revocaciones tienen que persistir
	 * aunque la respuesta sea un 401. Un alumno dado de BAJA no puede renovar la sesión (D-26); en la
	 * práctica su token ya quedó revocado al darlo de baja, pero esta verificación es la que lo deja
	 * explícito y no depende solo de eso.
	 */
	@Transactional(noRollbackFor = SesionInvalidaException.class)
	public AuthResponse refresh(RefreshRequest request) {
		Usuario usuario = refreshTokenService.rotar(request.refreshToken());
		Alumno alumno = alumnoDe(usuario).orElse(null);
		rechazarSiDadoDeBaja(alumno, SesionInvalidaException::new);
		return abrirSesion(usuario, coachIdDe(usuario), idDe(alumno));
	}

	/** Cierra la sesión del dispositivo revocando su refresh token. Las demás sesiones del usuario siguen. */
	@Transactional
	public void logout(RefreshRequest request) {
		refreshTokenService.revocar(request.refreshToken());
	}

	/** El id sale del JWT del llamador; nunca de un parámetro del cliente. */
	@Transactional(readOnly = true)
	public UsuarioResponse me(UUID usuarioId) {
		Usuario usuario = usuarioRepository.findById(usuarioId).orElseThrow(RecursoNoEncontradoException::new);
		return aResponse(usuario, coachIdDe(usuario), alumnoIdDe(usuario));
	}

	private AuthResponse abrirSesion(Usuario usuario, UUID coachId, UUID alumnoId) {
		return new AuthResponse(
				accessTokenService.emitir(usuario, coachId, alumnoId),
				refreshTokenService.emitir(usuario),
				AuthResponse.TIPO_BEARER,
				accessTokenService.segundosDeVida(),
				aResponse(usuario, coachId, alumnoId));
	}

	private UUID coachIdDe(Usuario usuario) {
		return coachRepository.findByUsuarioId(usuario.getId()).map(Coach::getId).orElse(null);
	}

	private UUID alumnoIdDe(Usuario usuario) {
		return alumnoRepository.findByUsuarioId(usuario.getId()).map(Alumno::getId).orElse(null);
	}

	private Optional<Alumno> alumnoDe(Usuario usuario) {
		return alumnoRepository.findByUsuarioId(usuario.getId());
	}

	private static UUID idDe(Alumno alumno) {
		return alumno != null ? alumno.getId() : null;
	}

	/**
	 * Pausado no bloquea nada (D-26): es una pausa temporal y el alumno sigue pudiendo loguearse y
	 * usar la app. Solo BAJA rechaza, con el mismo error genérico que ya usa cada camino (login o
	 * refresh) para no revelar que la cuenta existe pero está dada de baja.
	 */
	private static void rechazarSiDadoDeBaja(Alumno alumno, Supplier<RuntimeException> error) {
		if (alumno != null && alumno.getEstado() == EstadoAlumno.BAJA) {
			throw error.get();
		}
	}

	private static UsuarioResponse aResponse(Usuario usuario, UUID coachId, UUID alumnoId) {
		return new UsuarioResponse(usuario.getId(), usuario.getNombre(), usuario.getEmail(), usuario.getRol(),
				coachId, alumnoId);
	}
}
