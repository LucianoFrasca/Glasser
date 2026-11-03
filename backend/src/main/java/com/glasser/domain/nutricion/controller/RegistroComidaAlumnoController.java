package com.glasser.domain.nutricion.controller;

import java.time.LocalDate;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.nutricion.dto.RegistrarComidaRequest;
import com.glasser.domain.nutricion.dto.RegistroComidaResponse;
import com.glasser.domain.nutricion.dto.RegistrosDelDiaResponse;
import com.glasser.domain.nutricion.service.RegistroComidaService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Registro de comidas del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno/registros-comida")
@Tag(name = "Registro de comidas (alumno)",
		description = "Lo que el alumno autenticado comió de su plan. El alta es idempotente: el id lo genera el "
				+ "dispositivo y repetir el mismo request devuelve lo ya creado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class RegistroComidaAlumnoController {

	private final RegistroComidaService registroService;

	public RegistroComidaAlumnoController(RegistroComidaService registroService) {
		this.registroService = registroService;
	}

	@PostMapping
	@Operation(summary = "Registrar una comida",
			description = "Registra lo que el alumno comió de una comida de su plan, de la versión vigente o de una ya "
					+ "cerrada. \"Comí lo asignado\" es el pedido mínimo: id, comidaPlanificadaId, fecha y modalidad "
					+ "PLAN_COMPLETO. EDITADO lleva alimentos del plan con otra cantidad o porción (o menos alimentos), "
					+ "REEMPLAZADO lleva al menos un alimento que no es del plan y LIBRE lleva solo una descripción. "
					+ "Los macros los calcula el servidor (cantidad × macros de la porción); en LIBRE vienen en null. "
					+ "Los alimentos pueden ser globales o MANUAL del propio alumno. Idempotente: si el id ya existe "
					+ "para este alumno responde 200 con el registro existente, sin crear otro ni modificarlo (el "
					+ "resto del cuerpo se ignora).")
	@ApiResponse(responseCode = "201", description = "Registro creado")
	@ApiResponse(responseCode = "200", description = "El id ya existía para este alumno: se devuelve ese registro")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): falta un campo, alimentos o descripción que no "
					+ "corresponden a la modalidad, fecha futura (más de un día adelante) o anterior a 2020, fecha que no "
					+ "es el día de la semana de la comida, alimento o porción inexistente o no disponible, cantidad "
					+ "inválida, o un EDITADO/REEMPLAZADO que no se distingue de lo asignado",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "La comida no es del plan del alumno, el id es de otro alumno o la cuenta está dada de baja "
					+ "(código NO_ENCONTRADO, mismo mensaje en todos los casos)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO (el alumno todavía no aceptó el consentimiento de datos de salud), "
					+ "COMIDA_YA_REGISTRADA (esa comida ya tiene un registro en esa fecha con otro id) o "
					+ "LIMITE_DE_REGISTROS_DE_COMIDA (ya hay 16 registros en esa fecha)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<RegistroComidaResponse> registrar(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody RegistrarComidaRequest request) {
		ResultadoDeAlta<RegistroComidaResponse> resultado = registroService.registrar(IdentidadDelToken.alumnoId(jwt),
				IdentidadDelToken.usuarioId(jwt), request);
		return ResponseEntity.status(resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(resultado.recurso());
	}

	@GetMapping
	@Operation(summary = "Mis comidas registradas de un día",
			description = "Devuelve las comidas que el alumno registró en la fecha, en el orden del plan, cada una con "
					+ "lo asignado y lo consumido, y el comparativo del día (kcal, proteínas, carbohidratos y grasas, "
					+ "asignado contra consumido). Las comidas LIBRE cuentan como registradas pero no suman macros. "
					+ "Sin registros en la fecha devuelve la lista vacía y el consumido en 0.")
	@ApiResponse(responseCode = "200", description = "Registros del día y comparativo")
	@ApiResponse(responseCode = "400",
			description = "Falta la fecha o no es AAAA-MM-DD, es futura (más de un día adelante) o anterior a 2020 "
					+ "(código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public RegistrosDelDiaResponse delDia(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Día a consultar, AAAA-MM-DD", example = "2026-10-26")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
		return registroService.delDia(IdentidadDelToken.alumnoId(jwt), fecha);
	}
}
