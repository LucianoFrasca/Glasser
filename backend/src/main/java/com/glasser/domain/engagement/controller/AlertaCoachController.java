package com.glasser.domain.engagement.controller;

import java.util.List;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.engagement.dto.AlertaResponse;
import com.glasser.domain.engagement.service.AlertaCoachService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Alertas de un alumno para su coach. El {@code coachId} sale siempre del access token. */
@RestController
@RequestMapping("/api/alumnos/{alumnoId}/alertas")
@Tag(name = "Alertas (coach)", description = "Alertas de inactividad de los alumnos del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class AlertaCoachController {

	private final AlertaCoachService alertaService;

	public AlertaCoachController(AlertaCoachService alertaService) {
		this.alertaService = alertaService;
	}

	@GetMapping
	@Operation(summary = "Alertas de un alumno",
			description = "Las últimas 100 alertas del alumno, abiertas o vistas, de la semana más nueva a la más vieja. "
					+ "No genera alertas nuevas: se generan al leer el tablero.")
	@ApiResponse(responseCode = "200", description = "Alertas del alumno, posiblemente vacío")
	@ApiResponse(responseCode = "404", description = "El alumno no existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public List<AlertaResponse> listar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		return alertaService.listar(IdentidadDelToken.coachId(jwt), alumnoId);
	}

	@PostMapping("/{alertaId}/vista")
	@Operation(summary = "Marcar una alerta como vista",
			description = "Idempotente: marcar vista una alerta ya vista devuelve 200 con la misma alerta. Una alerta vista "
					+ "no se regenera en su semana.")
	@ApiResponse(responseCode = "200", description = "La alerta, en estado VISTA")
	@ApiResponse(responseCode = "404",
			description = "El alumno o la alerta no existen, son de otro coach, o la alerta no es de ese alumno "
					+ "(código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlertaResponse marcarVista(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@PathVariable UUID alertaId) {
		return alertaService.marcarVista(IdentidadDelToken.coachId(jwt), alumnoId, alertaId);
	}
}
