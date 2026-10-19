package com.glasser.domain.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Par de tokens y datos del usuario")
public record AuthResponse(
		@Schema(description = "JWT de vida corta; se manda en Authorization: Bearer") String accessToken,
		@Schema(description = "Token opaco de un solo uso; cada refresh devuelve uno nuevo") String refreshToken,
		@Schema(example = "Bearer") String tipo,
		@Schema(description = "Segundos de vida del access token", example = "900") long expiraEnSegundos,
		UsuarioResponse usuario) {

	public static final String TIPO_BEARER = "Bearer";
}
