package com.glasser.domain.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.glasser.config.JwtProperties;
import com.glasser.domain.auth.entity.Usuario;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Emite access tokens JWT HS256 con los claims {@code sub} (id del usuario), {@code rol},
 * {@code coachId} y {@code alumnoId}.
 */
@Service
public class AccessTokenService {

	public static final String CLAIM_ROL = "rol";
	public static final String CLAIM_COACH_ID = "coachId";
	public static final String CLAIM_ALUMNO_ID = "alumnoId";

	private final JwtEncoder jwtEncoder;
	private final Duration vida;
	private final Clock clock;

	public AccessTokenService(JwtEncoder jwtEncoder, JwtProperties properties, Clock clock) {
		this.jwtEncoder = jwtEncoder;
		this.vida = Duration.ofMinutes(properties.accessTtlMinutes());
		this.clock = clock;
	}

	/**
	 * @param coachId  id del coach del usuario; null si el usuario no es coach (el claim se omite)
	 * @param alumnoId id del alumno del usuario; null si el usuario no es alumno (el claim se omite).
	 *                 Un usuario nunca lleva los dos: COACH no tiene alumnoId y ALUMNO no tiene coachId.
	 */
	public String emitir(Usuario usuario, UUID coachId, UUID alumnoId) {
		Instant ahora = clock.instant();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
				.subject(usuario.getId().toString())
				.claim(CLAIM_ROL, usuario.getRol().name())
				.issuedAt(ahora)
				.expiresAt(ahora.plus(vida));
		if (coachId != null) {
			claims.claim(CLAIM_COACH_ID, coachId.toString());
		}
		if (alumnoId != null) {
			claims.claim(CLAIM_ALUMNO_ID, alumnoId.toString());
		}
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
	}

	public long segundosDeVida() {
		return vida.toSeconds();
	}
}
