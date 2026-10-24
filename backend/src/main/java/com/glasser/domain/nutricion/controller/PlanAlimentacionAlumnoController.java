package com.glasser.domain.nutricion.controller;

import com.glasser.config.OpenApiConfig;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Plan de alimentación del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno/plan-alimentacion")
@Tag(name = "Plan de alimentación (alumno)", description = "Plan de alimentación vigente del alumno autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class PlanAlimentacionAlumnoController {

	private final PlanAlimentacionService planService;

	public PlanAlimentacionAlumnoController(PlanAlimentacionService planService) {
		this.planService = planService;
	}

	@GetMapping
	@Operation(summary = "Mi plan de alimentación vigente",
			description = "Devuelve la versión vigente con sus días de la semana, comidas y alimentos en orden, y "
					+ "los totales de cada día. Si el coach todavía no le asignó un plan responde 204 sin cuerpo "
					+ "(no es un error).")
	@ApiResponse(responseCode = "200", description = "Versión vigente del plan")
	@ApiResponse(responseCode = "204", description = "Todavía no tiene plan asignado")
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<PlanAlimentacionResponse> vigente(@AuthenticationPrincipal Jwt jwt) {
		return planService.vigentePropio(IdentidadDelToken.alumnoId(jwt)).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}
}
