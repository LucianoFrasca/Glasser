package com.glasser.domain.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import com.glasser.config.JwtProperties;
import com.glasser.domain.auth.entity.RefreshToken;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.auth.repository.RefreshTokenRepository;
import com.glasser.shared.error.SesionInvalidaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens opacos y rotativos. El valor en claro (32 bytes aleatorios en base64url) solo
 * viaja al cliente; en la base queda su SHA-256. Cada token sirve una vez: si llega uno ya
 * revocado se asume robo y se revocan todos los del usuario.
 */
@Service
public class RefreshTokenService {

	private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
	private static final int BYTES_DEL_TOKEN = 32;

	private final RefreshTokenRepository repository;
	private final Duration vida;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties, Clock clock) {
		this.repository = repository;
		this.vida = Duration.ofDays(properties.refreshTtlDays());
		this.clock = clock;
	}

	/** Crea y persiste un refresh token nuevo. Devuelve el valor en claro, que no se vuelve a poder leer. */
	@Transactional
	public String emitir(Usuario usuario) {
		byte[] bytes = new byte[BYTES_DEL_TOKEN];
		random.nextBytes(bytes);
		String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		Instant ahora = clock.instant();
		repository.save(new RefreshToken(usuario, hash(valor), ahora.plus(vida), ahora));
		return valor;
	}

	/**
	 * Revoca el token presentado y devuelve su dueño para que se emita un par nuevo. Lanza
	 * {@link SesionInvalidaException} si no existe, venció o ya se había usado; en el último caso
	 * además revoca toda la familia. El llamador no debe hacer rollback ante esa excepción.
	 */
	@Transactional(noRollbackFor = SesionInvalidaException.class)
	public Usuario rotar(String valor) {
		RefreshToken token = repository.findByHash(hash(valor)).orElseThrow(SesionInvalidaException::new);
		Instant ahora = clock.instant();
		if (token.estaRevocado()) {
			repository.revocarTodosDelUsuario(token.getUsuario().getId(), ahora);
			log.warn("Se reutilizó un refresh token revocado; se revocaron todos los del usuario {}",
					token.getUsuario().getId());
			throw new SesionInvalidaException();
		}
		if (token.estaVencido(ahora)) {
			throw new SesionInvalidaException();
		}
		token.revocar(ahora);
		return token.getUsuario();
	}

	/**
	 * Revoca el token presentado si sigue vigente. Si no existe o ya estaba revocado no hace nada:
	 * el logout es idempotente y no revela si el token era válido. A diferencia de {@link #rotar},
	 * un token ya revocado no dispara la revocación de toda la familia, porque cerrar sesión con un
	 * token viejo (por ejemplo, tras perder la respuesta de un refresh) no es señal de robo.
	 */
	@Transactional
	public void revocar(String valor) {
		Instant ahora = clock.instant();
		repository.findByHash(hash(valor))
				.filter(token -> !token.estaRevocado())
				.ifPresent(token -> token.revocar(ahora));
	}

	static String hash(String valor) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 no está disponible en la JVM", e);
		}
	}
}
