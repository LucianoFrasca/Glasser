package com.glasser.domain.nutricion.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.nutricion.dto.GuardarPlanAlimentacionRequest;
import com.glasser.domain.nutricion.dto.PlanAlimentacionResponse;
import com.glasser.domain.nutricion.service.PlanAlimentacionService;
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
 * Plan de alimentación de un alumno, visto por su coach. El {@code coachId} sale siempre del access token:
 * un alumno de otro coach, inexistente o dado de baja responde 404.
 */
@RestController
@RequestMapping("/api/alumnos/{alumnoId}/plan-alimentacion")
@Tag(name = "Plan de alimentación (coach)", description = "Plan de alimentación versionado de un alumno del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class PlanAlimentacionCoachController {

	private final PlanAlimentacionService planService;

	public PlanAlimentacionCoachController(PlanAlimentacionService planService) {
		this.planService = planService;
	}

	@GetMapping
	@Operation(summary = "Plan de alimentación vigente de un alumno",
			description = "Devuelve la versión vigente con sus días de la semana, comidas y alimentos en orden, y "
					+ "los totales de cada día. Si el alumno todavía no tiene plan responde 204 sin cuerpo "
					+ "(no es un error).")
	@ApiResponse(responseCode = "200", description = "Versión vigente del plan")
	@ApiResponse(responseCode = "204", description = "El alumno es del coach pero todavía no tiene plan")
	@ApiResponse(responseCode = "404", description = "El alumno no existe, es de otro coach o está dado de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<PlanAlimentacionResponse> vigente(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID alumnoId) {
		return planService.vigenteDelCoach(IdentidadDelToken.coachId(jwt), alumnoId).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@PutMapping
	@Operation(summary = "Guarda el plan completo como una versión nueva",
			description = "Recibe los días de la semana con sus comidas y alimentos. Sin plan previo crea la "
					+ "versión 1; si ya hay uno, cierra la vigente (fecha de fin) y crea la siguiente. Las versiones "
					+ "cerradas no se modifican. Solo se pueden usar alimentos globales o alimentos manuales cargados "
					+ "por el propio coach. Los macros de cada alimento y los totales de cada día se calculan en el "
					+ "servidor. Responde con la versión creada.")
	@ApiResponse(responseCode = "200", description = "Versión creada")
	@ApiResponse(responseCode = "400", description = "Datos inválidos, día repetido, alimento que no existe o no está disponible, o porción que no es del alimento (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "El alumno no existe, es de otro coach o está dado de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409", description = "Otro guardado del mismo plan se procesó al mismo tiempo (código CONFLICTO_CONCURRENCIA)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public PlanAlimentacionResponse guardar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@Valid @RequestBody GuardarPlanAlimentacionRequest request) {
		return planService.guardar(IdentidadDelToken.coachId(jwt), IdentidadDelToken.usuarioId(jwt), alumnoId, request);
	}
}
