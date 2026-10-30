package com.glasser.domain.engagement.controller;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.engagement.dto.RachaResponse;
import com.glasser.domain.engagement.dto.ZonaHorariaRequest;
import com.glasser.domain.engagement.service.EngagementAlumnoService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Racha y zona horaria del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno")
@Tag(name = "Constancia (alumno)", description = "Racha de días con actividad y zona horaria del alumno autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class EngagementAlumnoController {

	private final EngagementAlumnoService engagementService;

	public EngagementAlumnoController(EngagementAlumnoService engagementService) {
		this.engagementService = engagementService;
	}

	@GetMapping("/engagement/racha")
	@Operation(summary = "Mi racha",
			description = "Días seguidos con un entrenamiento finalizado o una comida registrada, cortados en la zona "
					+ "horaria del alumno. Un día sin actividad entre dos días con actividad no corta la racha; dos "
					+ "seguidos, sí. El peso no cuenta. enRiesgoHoy es true si hay racha y hoy todavía no hubo "
					+ "actividad. La semana empieza el lunes.")
	@ApiResponse(responseCode = "200", description = "Racha actual y máxima")
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public RachaResponse racha(@AuthenticationPrincipal Jwt jwt) {
		return engagementService.racha(IdentidadDelToken.alumnoId(jwt));
	}

	@PutMapping("/zona-horaria")
	@Operation(summary = "Cambiar mi zona horaria",
			description = "Guarda la zona IANA del alumno (por ejemplo America/Santiago). Vale desde ese momento: la "
					+ "actividad ya registrada conserva el día en que ocurrió.")
	@ApiResponse(responseCode = "204", description = "Zona guardada")
	@ApiResponse(responseCode = "400", description = "Zona vacía o inexistente (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<Void> cambiarZona(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody ZonaHorariaRequest request) {
		engagementService.cambiarZona(IdentidadDelToken.alumnoId(jwt), request);
		return ResponseEntity.noContent().build();
	}
}
