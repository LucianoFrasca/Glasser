package com.glasser.domain.engagement.controller;

import java.util.List;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.engagement.dto.AlumnoTableroResponse;
import com.glasser.domain.engagement.service.TableroService;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tablero del coach. El {@code coachId} sale siempre del access token. */
@RestController
@RequestMapping("/api/coach/tablero")
@Tag(name = "Tablero (coach)", description = "Resumen semanal de los alumnos activos del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class TableroCoachController {

	private final TableroService tableroService;

	public TableroCoachController(TableroService tableroService) {
		this.tableroService = tableroService;
	}

	@GetMapping
	@Operation(summary = "Tablero del coach",
			description = "Una fila por alumno activo que ya aceptó el consentimiento, ordenadas por nombre: entrenamientos "
					+ "finalizados y adherencia alimentaria de la semana (que empieza el lunes en la zona de cada alumno), "
					+ "racha, última actividad, si está inactivo y sus alertas abiertas. Los pausados, dados de baja y sin "
					+ "consentimiento no aparecen. No incluye peso ni otros datos de salud. Leerlo genera las alertas que "
					+ "correspondan (INACTIVIDAD, SIN_ENTRENAR, RACHA_PERDIDA), sin duplicarlas.")
	@ApiResponse(responseCode = "200", description = "Filas del tablero, posiblemente vacío")
	public List<AlumnoTableroResponse> tablero(@AuthenticationPrincipal Jwt jwt) {
		return tableroService.tablero(IdentidadDelToken.coachId(jwt));
	}
}
