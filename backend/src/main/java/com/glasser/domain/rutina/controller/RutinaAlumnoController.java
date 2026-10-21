package com.glasser.domain.rutina.controller;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.rutina.dto.RutinaResponse;
import com.glasser.domain.rutina.service.RutinaService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Rutina del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno/rutina")
@Tag(name = "Rutinas (alumno)", description = "Rutina vigente del alumno autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class RutinaAlumnoController {

	private final RutinaService rutinaService;

	public RutinaAlumnoController(RutinaService rutinaService) {
		this.rutinaService = rutinaService;
	}

	@GetMapping
	@Operation(summary = "Mi rutina vigente",
			description = "Devuelve la versión vigente con sus días y ejercicios en orden. Si el coach todavía "
					+ "no le asignó una rutina responde 204 sin cuerpo (no es un error).")
	@ApiResponse(responseCode = "200", description = "Versión vigente de la rutina")
	@ApiResponse(responseCode = "204", description = "Todavía no tiene rutina asignada")
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<RutinaResponse> vigente(@AuthenticationPrincipal Jwt jwt) {
		return rutinaService.vigentePropia(IdentidadDelToken.alumnoId(jwt)).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}
}
