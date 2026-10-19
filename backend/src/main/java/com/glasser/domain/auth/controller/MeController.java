package com.glasser.domain.auth.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.auth.dto.UsuarioResponse;
import com.glasser.domain.auth.service.AuthService;
import com.glasser.shared.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@Tag(name = "Auth")
public class MeController {

	private final AuthService authService;

	public MeController(AuthService authService) {
		this.authService = authService;
	}

	@GetMapping
	@Operation(summary = "Datos del usuario autenticado",
			description = "El usuario sale del access token, no de un parámetro.",
			security = @SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER))
	@ApiResponse(responseCode = "200", description = "Usuario autenticado")
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public UsuarioResponse me(@AuthenticationPrincipal Jwt jwt) {
		return authService.me(UUID.fromString(jwt.getSubject()));
	}
}
