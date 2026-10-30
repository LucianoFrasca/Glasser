package com.glasser.domain.progreso.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.progreso.dto.RegistroPesoResponse;
import com.glasser.domain.progreso.service.RegistroPesoService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lectura del peso de un alumno por su coach. El {@code coachId} sale siempre del access token. */
@RestController
@RequestMapping("/api/alumnos/{alumnoId}/registros-peso")
@Tag(name = "Peso (coach)", description = "Peso corporal de los alumnos del coach autenticado. Solo lectura.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class RegistroPesoCoachController {

	private final RegistroPesoService pesoService;

	public RegistroPesoCoachController(RegistroPesoService pesoService) {
		this.pesoService = pesoService;
	}

	@GetMapping
	@Operation(summary = "Pesos de un alumno",
			description = "Pesos del alumno entre desde y hasta (extremos incluidos), del más viejo al más nuevo. "
					+ "Sin parámetros devuelve los últimos 90 días. El rango no puede pasar de 366 días. Las fotos de "
					+ "progreso no se exponen al coach.")
	@ApiResponse(responseCode = "200", description = "Pesos del rango, posiblemente vacío")
	@ApiResponse(responseCode = "400",
			description = "Rango inválido (código VALIDACION): desde posterior a hasta o de más de 366 días",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "El alumno no existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public List<RegistroPesoResponse> listar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@Parameter(description = "Primer día, AAAA-MM-DD. Por defecto, 90 días antes de hasta")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@Parameter(description = "Último día, AAAA-MM-DD. Por defecto, hoy (UTC)")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
		return pesoService.listarParaCoach(IdentidadDelToken.coachId(jwt), alumnoId, desde, hasta);
	}
}
