package com.glasser.domain.engagement.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.engagement.dto.ResumenSemanalResponse;
import com.glasser.domain.engagement.service.ResumenSemanalService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Resumen semanal de un alumno para su coach. El {@code coachId} sale siempre del access token. */
@RestController
@RequestMapping("/api/alumnos/{alumnoId}/resumen-semanal")
@Tag(name = "Resumen semanal (coach)", description = "Foto de una semana cerrada de un alumno del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class ResumenSemanalCoachController {

	private final ResumenSemanalService resumenService;

	public ResumenSemanalCoachController(ResumenSemanalService resumenService) {
		this.resumenService = resumenService;
	}

	@GetMapping
	@Operation(summary = "Resumen semanal de un alumno",
			description = "Entrenamientos, series, volumen, comidas, adherencia alimentaria, racha al cierre y variación de "
					+ "peso de una semana cerrada (lunes a domingo en la zona del alumno). Sin semana devuelve la última "
					+ "cerrada. La primera lectura calcula y guarda la foto; después no cambia aunque lleguen registros "
					+ "tardíos de esa semana. Solo alumnos activos que ya aceptaron el consentimiento.")
	@ApiResponse(responseCode = "200", description = "Resumen de la semana")
	@ApiResponse(responseCode = "204",
			description = "Esa semana no tiene resumen: está en curso, es futura, es anterior al consentimiento del alumno "
					+ "o tiene más de 12 semanas")
	@ApiResponse(responseCode = "400", description = "La semana no tiene formato AAAA-MM-DD o no es lunes (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El alumno no existe, es de otro coach o no está activo con consentimiento (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<ResumenSemanalResponse> resumen(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@Parameter(description = "Lunes de la semana, AAAA-MM-DD. Si falta, la última semana cerrada",
					example = "2026-10-26") @RequestParam(required = false) String semana) {
		return resumenService.delCoach(IdentidadDelToken.coachId(jwt), alumnoId, semana)
				.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}
}
