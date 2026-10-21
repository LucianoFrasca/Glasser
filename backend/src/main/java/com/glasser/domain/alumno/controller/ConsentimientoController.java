package com.glasser.domain.alumno.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.alumno.dto.AlumnoResponse;
import com.glasser.domain.alumno.dto.ConsentimientoRequest;
import com.glasser.domain.alumno.service.AlumnoService;
import com.glasser.domain.auth.service.AccessTokenService;
import com.glasser.shared.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Acciones del propio alumno autenticado. El {@code alumnoId} sale siempre del access token. */
@RestController
@RequestMapping("/api/alumno")
@Tag(name = "Alumno", description = "Acciones del alumno autenticado sobre su propio perfil.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class ConsentimientoController {

	private final AlumnoService alumnoService;

	public ConsentimientoController(AlumnoService alumnoService) {
		this.alumnoService = alumnoService;
	}

	@PostMapping("/consentimiento")
	@Operation(summary = "Acepta el consentimiento de datos de salud",
			description = "Inmutable (RNF-27): un segundo intento responde 409. Si el alumno estaba INVITADO, "
					+ "pasa a ACTIVO.")
	@ApiResponse(responseCode = "200", description = "Consentimiento aceptado")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "Ya se había aceptado antes (código CONSENTIMIENTO_YA_ACEPTADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlumnoResponse aceptar(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody ConsentimientoRequest request) {
		return alumnoService.aceptarConsentimiento(alumnoIdDe(jwt));
	}

	private static UUID alumnoIdDe(Jwt jwt) {
		return UUID.fromString(jwt.getClaimAsString(AccessTokenService.CLAIM_ALUMNO_ID));
	}
}
