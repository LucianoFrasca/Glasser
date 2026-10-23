package com.glasser.shared.security;

import java.util.UUID;

import com.glasser.domain.auth.service.AccessTokenService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;

/**
 * Lee del access token el id del coach o del alumno autenticado. Un claim ausente o que no es un
 * UUID se trata como acceso denegado (403) y nunca como un error interno: el token tiene firma
 * válida pero no sirve para este rol.
 */
public final class IdentidadDelToken {

	private IdentidadDelToken() {
	}

	public static UUID coachId(Jwt jwt) {
		return leer(jwt, AccessTokenService.CLAIM_COACH_ID);
	}

	public static UUID alumnoId(Jwt jwt) {
		return leer(jwt, AccessTokenService.CLAIM_ALUMNO_ID);
	}

	/** Id del usuario (claim {@code sub}), común al coach y al alumno. */
	public static UUID usuarioId(Jwt jwt) {
		return leer(jwt, JwtClaimNames.SUB);
	}

	private static UUID leer(Jwt jwt, String claim) {
		String valor = jwt.getClaimAsString(claim);
		if (valor == null) {
			throw new AccessDeniedException("Falta el claim " + claim);
		}
		try {
			return UUID.fromString(valor);
		}
		catch (IllegalArgumentException e) {
			throw new AccessDeniedException("El claim " + claim + " no es válido");
		}
	}
}
