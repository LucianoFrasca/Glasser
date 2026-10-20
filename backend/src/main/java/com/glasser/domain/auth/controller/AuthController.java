package com.glasser.domain.auth.controller;

import com.glasser.domain.auth.dto.AuthResponse;
import com.glasser.domain.auth.dto.LoginRequest;
import com.glasser.domain.auth.dto.RefreshRequest;
import com.glasser.domain.auth.dto.RegistroCoachRequest;
import com.glasser.domain.auth.service.AuthService;
import com.glasser.shared.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Registro, inicio y cierre de sesión, y renovación de la sesión. Endpoints públicos.")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/registro-coach")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Registra un coach",
			description = "Crea la cuenta con rol COACH y abre la sesión. El rol no se puede elegir.")
	@ApiResponse(responseCode = "201", description = "Cuenta creada")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409", description = "Ya existe una cuenta con ese email (código EMAIL_EN_USO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AuthResponse registrarCoach(@Valid @RequestBody RegistroCoachRequest request) {
		return authService.registrarCoach(request);
	}

	@PostMapping("/login")
	@Operation(summary = "Inicia sesión",
			description = "Devuelve un access token y un refresh token. Email inexistente y contraseña "
					+ "incorrecta responden igual.")
	@ApiResponse(responseCode = "200", description = "Sesión abierta")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401", description = "Credenciales incorrectas (código CREDENCIALES_INVALIDAS)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AuthResponse login(@Valid @RequestBody LoginRequest request) {
		return authService.login(request);
	}

	@PostMapping("/refresh")
	@Operation(summary = "Renueva la sesión",
			description = "Rotativo: el refresh token enviado queda revocado y se emite un par nuevo. Si se "
					+ "envía uno ya usado, se revocan todos los del usuario y hay que iniciar sesión de nuevo.")
	@ApiResponse(responseCode = "200", description = "Par de tokens nuevo")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401",
			description = "Refresh token inexistente, vencido o reutilizado (código SESION_INVALIDA)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
		return authService.refresh(request);
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Cierra la sesión",
			description = "Revoca el refresh token enviado. No requiere access token, para poder cerrar sesión "
					+ "aunque haya vencido. Responde 204 aunque el token no exista o ya estuviera revocado.")
	@ApiResponse(responseCode = "204", description = "Sesión cerrada")
	@ApiResponse(responseCode = "400", description = "Datos inválidos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public void logout(@Valid @RequestBody RefreshRequest request) {
		authService.logout(request);
	}
}
