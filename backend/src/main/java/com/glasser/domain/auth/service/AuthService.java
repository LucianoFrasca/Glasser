package com.glasser.domain.auth.service;

import java.time.Clock;
import java.util.UUID;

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
			PasswordEncoder passwordEncoder, AccessTokenService accessTokenService,
			RefreshTokenService refreshTokenService, Clock clock) {
		this.usuarioRepository = usuarioRepository;
		this.coachRepository = coachRepository;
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
		return abrirSesion(usuario, coach.getId());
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
		return abrirSesion(usuario, coachIdDe(usuario));
	}

	/**
	 * Rota el refresh token: revoca el usado y emite un par nuevo. Si el token ya estaba revocado se
	 * revocan todos los del usuario. {@code noRollbackFor}: las revocaciones tienen que persistir
	 * aunque la respuesta sea un 401.
	 */
	@Transactional(noRollbackFor = SesionInvalidaException.class)
	public AuthResponse refresh(RefreshRequest request) {
		Usuario usuario = refreshTokenService.rotar(request.refreshToken());
		return abrirSesion(usuario, coachIdDe(usuario));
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
		return aResponse(usuario, coachIdDe(usuario));
	}

	private AuthResponse abrirSesion(Usuario usuario, UUID coachId) {
		return new AuthResponse(
				accessTokenService.emitir(usuario, coachId),
				refreshTokenService.emitir(usuario),
				AuthResponse.TIPO_BEARER,
				accessTokenService.segundosDeVida(),
				aResponse(usuario, coachId));
	}

	private UUID coachIdDe(Usuario usuario) {
		return coachRepository.findByUsuarioId(usuario.getId()).map(Coach::getId).orElse(null);
	}

	private static UsuarioResponse aResponse(Usuario usuario, UUID coachId) {
		return new UsuarioResponse(usuario.getId(), usuario.getNombre(), usuario.getEmail(), usuario.getRol(),
				coachId);
	}
}
