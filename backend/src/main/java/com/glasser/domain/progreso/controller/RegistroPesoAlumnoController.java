package com.glasser.domain.progreso.controller;

import java.time.LocalDate;
import java.util.List;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.RegistroPesoRequest;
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
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Peso del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno/registros-peso")
@Tag(name = "Peso (alumno)",
		description = "Peso corporal del alumno autenticado, uno por fecha. Es un dato de salud: exige el "
				+ "consentimiento aceptado para guardarlo.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class RegistroPesoAlumnoController {

	private final RegistroPesoService pesoService;

	public RegistroPesoAlumnoController(RegistroPesoService pesoService) {
		this.pesoService = pesoService;
	}

	@PutMapping("/{fecha}")
	@Operation(summary = "Guardar el peso de un día",
			description = "Guarda el peso de la fecha (AAAA-MM-DD, hoy o hasta 7 días atrás). Hay un solo peso por "
					+ "día: si ya existía, se reemplaza (la última escritura gana). El id lo genera el dispositivo y "
					+ "repetir el mismo request da el mismo resultado. Responde 201 si ese día no tenía peso y 200 si "
					+ "ya lo tenía; el cuerpo es siempre el peso guardado.")
	@ApiResponse(responseCode = "201", description = "Peso creado")
	@ApiResponse(responseCode = "200", description = "Ese día ya tenía peso: se reemplazó o se repitió el mismo")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): kg fuera de 20 a 500 o con más de 1 decimal, fecha "
					+ "en el futuro o de más de 7 días atrás, o un id que ya es de un peso de otra fecha",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El id es de otro alumno o la cuenta está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO: el alumno todavía no aceptó el consentimiento de datos de salud",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<RegistroPesoResponse> guardar(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Fecha del peso, AAAA-MM-DD") @PathVariable
			@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
			@Valid @RequestBody RegistroPesoRequest request) {
		ResultadoDeAlta<RegistroPesoResponse> resultado = pesoService.guardar(IdentidadDelToken.alumnoId(jwt), fecha,
				request);
		return ResponseEntity.status(resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(resultado.recurso());
	}

	@GetMapping
	@Operation(summary = "Mis pesos",
			description = "Pesos del alumno entre desde y hasta (extremos incluidos), del más viejo al más nuevo. "
					+ "Sin parámetros devuelve los últimos 90 días. El rango no puede pasar de 366 días.")
	@ApiResponse(responseCode = "200", description = "Pesos del rango, posiblemente vacío")
	@ApiResponse(responseCode = "400",
			description = "Rango inválido (código VALIDACION): desde posterior a hasta o de más de 366 días",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public List<RegistroPesoResponse> listar(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Primer día, AAAA-MM-DD. Por defecto, 90 días antes de hasta")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@Parameter(description = "Último día, AAAA-MM-DD. Por defecto, hoy (UTC)")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
		return pesoService.listar(IdentidadDelToken.alumnoId(jwt), desde, hasta);
	}

	@DeleteMapping("/{fecha}")
	@Operation(summary = "Borrar el peso de un día",
			description = "Borra el peso de esa fecha. Si ese día no tenía peso responde 404: un reintento de un "
					+ "borrado que ya se hizo también lo recibe.")
	@ApiResponse(responseCode = "204", description = "Peso borrado")
	@ApiResponse(responseCode = "404", description = "No hay un peso del alumno en esa fecha (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<Void> borrar(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Fecha del peso, AAAA-MM-DD") @PathVariable
			@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
		pesoService.borrar(IdentidadDelToken.alumnoId(jwt), fecha);
		return ResponseEntity.noContent().build();
	}
}
