package com.glasser.domain.alumno.controller;

import java.util.List;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.alumno.dto.AltaAlumnoRequest;
import com.glasser.domain.alumno.dto.AltaAlumnoResponse;
import com.glasser.domain.alumno.dto.AlumnoResponse;
import com.glasser.domain.alumno.dto.EditarAlumnoRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestión de los alumnos del coach autenticado. El {@code coachId} sale siempre del access token,
 * nunca de la URL ni del cuerpo: un alumno de otro coach responde 404, igual que uno inexistente.
 */
@RestController
@RequestMapping("/api/alumnos")
@Tag(name = "Alumnos", description = "Alta, consulta y gestión de los alumnos del coach autenticado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class AlumnoController {

	private final AlumnoService alumnoService;

	public AlumnoController(AlumnoService alumnoService) {
		this.alumnoService = alumnoService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Da de alta e invita a un alumno",
			description = "Crea la cuenta con rol ALUMNO en estado INVITADO y genera una contraseña provisoria "
					+ "que se devuelve en claro una única vez. No se envía por email en esta parte (D-20).")
	@ApiResponse(responseCode = "201", description = "Alumno creado")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409", description = "Ya existe una cuenta con ese email (código EMAIL_EN_USO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AltaAlumnoResponse alta(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AltaAlumnoRequest request) {
		return alumnoService.altaEInvitacion(coachIdDe(jwt), request);
	}

	@GetMapping
	@Operation(summary = "Lista los alumnos del coach autenticado")
	@ApiResponse(responseCode = "200", description = "Alumnos del coach")
	public List<AlumnoResponse> listar(@AuthenticationPrincipal Jwt jwt) {
		return alumnoService.listar(coachIdDe(jwt));
	}

	@GetMapping("/{alumnoId}")
	@Operation(summary = "Detalle de un alumno")
	@ApiResponse(responseCode = "200", description = "Datos del alumno")
	@ApiResponse(responseCode = "404", description = "No existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlumnoResponse detalle(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		return alumnoService.detalle(coachIdDe(jwt), alumnoId);
	}

	@PatchMapping("/{alumnoId}")
	@Operation(summary = "Edita las restricciones de salud de un alumno")
	@ApiResponse(responseCode = "200", description = "Alumno actualizado")
	@ApiResponse(responseCode = "404", description = "No existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlumnoResponse editar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId,
			@Valid @RequestBody EditarAlumnoRequest request) {
		return alumnoService.editar(coachIdDe(jwt), alumnoId, request);
	}

	@PostMapping("/{alumnoId}/pausa")
	@Operation(summary = "Pausa a un alumno")
	@ApiResponse(responseCode = "200", description = "Alumno pausado")
	@ApiResponse(responseCode = "404", description = "No existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlumnoResponse pausar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		return alumnoService.pausar(coachIdDe(jwt), alumnoId);
	}

	@PostMapping("/{alumnoId}/reactivar")
	@Operation(summary = "Reactiva a un alumno pausado")
	@ApiResponse(responseCode = "200", description = "Alumno activo")
	@ApiResponse(responseCode = "404", description = "No existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlumnoResponse reactivar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		return alumnoService.reactivar(coachIdDe(jwt), alumnoId);
	}

	@DeleteMapping("/{alumnoId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Da de baja a un alumno",
			description = "Baja lógica: el alumno pasa a BAJA y no se borra ningún dato.")
	@ApiResponse(responseCode = "204", description = "Alumno dado de baja")
	@ApiResponse(responseCode = "404", description = "No existe o es de otro coach (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public void baja(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID alumnoId) {
		alumnoService.baja(coachIdDe(jwt), alumnoId);
	}

	private static UUID coachIdDe(Jwt jwt) {
		return UUID.fromString(jwt.getClaimAsString(AccessTokenService.CLAIM_COACH_ID));
	}
}
