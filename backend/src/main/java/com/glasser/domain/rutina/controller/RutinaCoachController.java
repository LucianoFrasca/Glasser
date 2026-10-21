package com.glasser.domain.rutina.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.rutina.dto.GuardarRutinaRequest;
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
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rutina de un alumno, vista por su coach. El {@code coachId} sale siempre del access token: un alumno
 * de otro coach, inexistente o dado de baja responde 404.
 */
@RestController
@RequestMapping("/api/alumnos/{alumnoId}/rutina")
@Tag(name = "Rutinas (coach)", description = "Rutina versionada de un alumno del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class RutinaCoachController {

	private final RutinaService rutinaService;

	public RutinaCoachController(RutinaService rutinaService) {
		this.rutinaService = rutinaService;
	}

	@GetMapping
	@Operation(summary = "Rutina vigente de un alumno",
			description = "Devuelve la versión vigente con sus días y ejercicios en orden. Si el alumno todavía "
					+ "no tiene rutina responde 204 sin cuerpo (no es un error).")
	@ApiResponse(responseCode = "200", description = "Versión vigente de la rutina")
	@ApiResponse(responseCode = "204", description = "El alumno es del coach pero todavía no tiene rutina")
	@ApiResponse(responseCode = "404", description = "El alumno no existe, es de otro coach o está dado de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<RutinaResponse> vigente(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		return rutinaService.vigenteDelCoach(IdentidadDelToken.coachId(jwt), alumnoId).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@PutMapping
	@Operation(summary = "Guarda la rutina completa como una versión nueva",
			description = "Recibe todos los días con sus ejercicios. Sin rutina previa crea la versión 1; si ya "
					+ "hay una, cierra la vigente (fecha de fin) y crea la siguiente. Las versiones cerradas no "
					+ "se modifican. Responde con la versión creada.")
	@ApiResponse(responseCode = "200", description = "Versión creada")
	@ApiResponse(responseCode = "400", description = "Datos inválidos, día sin ejercicios o ejercicio que no existe en el catálogo (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "El alumno no existe, es de otro coach o está dado de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409", description = "Otro guardado de la misma rutina se procesó al mismo tiempo (código CONFLICTO_CONCURRENCIA)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public RutinaResponse guardar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@Valid @RequestBody GuardarRutinaRequest request) {
		return rutinaService.guardar(IdentidadDelToken.coachId(jwt), alumnoId, request);
	}
}
