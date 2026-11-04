package com.glasser.domain.entrenamiento.controller;

import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.entrenamiento.dto.EntrenamientoResponse;
import com.glasser.domain.entrenamiento.dto.EntrenamientosPaginaResponse;
import com.glasser.domain.entrenamiento.dto.FinalizarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.IniciarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.RegistrarSerieRequest;
import com.glasser.domain.entrenamiento.dto.SerieResponse;
import com.glasser.domain.entrenamiento.service.EntrenamientoService;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Entrenamientos del propio alumno. El {@code alumnoId} sale siempre del access token, nunca de la URL. */
@RestController
@RequestMapping("/api/alumno/entrenamientos")
@Tag(name = "Entrenamientos (alumno)",
		description = "Sesiones de entrenamiento y series del alumno autenticado. Las creaciones son idempotentes: "
				+ "el id lo genera el dispositivo y repetir el mismo request devuelve lo ya creado.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class EntrenamientoAlumnoController {

	private final EntrenamientoService entrenamientoService;

	public EntrenamientoAlumnoController(EntrenamientoService entrenamientoService) {
		this.entrenamientoService = entrenamientoService;
	}

	@PostMapping
	@Operation(summary = "Empezar un entrenamiento",
			description = "Crea la sesión EN_CURSO de un día de la rutina del alumno. La versión de la rutina se "
					+ "deriva del día: puede ser la vigente o una ya cerrada, para que una sesión hecha sin "
					+ "conexión se sincronice igual. Idempotente: si el id ya existe para este alumno responde 200 "
					+ "con la sesión existente, sin crear otra ni modificarla (el resto del cuerpo se ignora).")
	@ApiResponse(responseCode = "201", description = "Sesión creada")
	@ApiResponse(responseCode = "200", description = "El id ya existía para este alumno: se devuelve esa sesión")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): falta un campo o la fecha está más de 5 minutos en el "
					+ "futuro o es anterior a 2020",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El día no es de la rutina del alumno, el id es de otro alumno o la cuenta está dada de baja "
					+ "(código NO_ENCONTRADO, mismo mensaje en todos los casos)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO (el alumno todavía no aceptó el consentimiento de datos de salud) o "
					+ "LIMITE_DE_ENTRENAMIENTOS: ya hay 20 sesiones que empiezan a menos de 24 horas de esta",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<EntrenamientoResponse> iniciar(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody IniciarEntrenamientoRequest request) {
		return respuesta(entrenamientoService.iniciar(IdentidadDelToken.alumnoId(jwt), request));
	}

	@PostMapping("/{entrenamientoId}/series")
	@Operation(summary = "Registrar una serie",
			description = "Agrega una serie a un entrenamiento EN_CURSO. Guarda el ejercicio que se hizo y, si "
					+ "corresponde o reemplaza a uno planificado, cuál; sin ejercicioRutinaId es un ejercicio "
					+ "extra. El RIR es opcional y solo se valida su rango. Idempotente: si el id de la serie ya "
					+ "existe en este entrenamiento responde 200 con la serie existente, incluso si la sesión ya "
					+ "se finalizó.")
	@ApiResponse(responseCode = "201", description = "Serie creada")
	@ApiResponse(responseCode = "200", description = "El id de la serie ya existía en este entrenamiento: se devuelve esa serie")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): peso fuera de 0 a 999,99, repeticiones fuera de 1 a "
					+ "100, RIR fuera de 0 a 5, orden fuera de 1 a 200, fecha más de 5 minutos en el futuro o anterior "
					+ "a 2020, "
					+ "ejercicio que no está en el catálogo o ejercicioRutinaId que no es del día del entrenamiento",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El entrenamiento no existe o es de otro alumno, el id de la serie es de otro entrenamiento "
					+ "o la cuenta está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO (falta aceptar el consentimiento de datos de salud), "
					+ "ENTRENAMIENTO_FINALIZADO (la sesión ya terminó y la serie es nueva), ORDEN_REPETIDO (otra "
					+ "serie ya tiene ese orden en el entrenamiento) o CONFLICTO_CONCURRENCIA (otro pedido sobre la "
					+ "misma sesión no terminó a tiempo: reintentá)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<SerieResponse> registrarSerie(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID entrenamientoId, @Valid @RequestBody RegistrarSerieRequest request) {
		return respuesta(entrenamientoService.registrarSerie(IdentidadDelToken.alumnoId(jwt), entrenamientoId, request));
	}

	@PostMapping("/{entrenamientoId}/finalizar")
	@Operation(summary = "Finalizar un entrenamiento",
			description = "Pasa la sesión a FINALIZADO y la devuelve con sus series. Idempotente: si ya estaba "
					+ "finalizada responde 200 con la sesión existente, sin cambiar su finalizadoEn.")
	@ApiResponse(responseCode = "200", description = "Sesión finalizada, con sus series ordenadas")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): finalizadoEn anterior al inicio, anterior a 2020 o "
					+ "más de 5 minutos en el futuro",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El entrenamiento no existe o es de otro alumno, o la cuenta está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO (falta aceptar el consentimiento de datos de salud) o "
					+ "CONFLICTO_CONCURRENCIA (otro pedido sobre la misma sesión no terminó a tiempo; reintentá)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public EntrenamientoResponse finalizar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID entrenamientoId,
			@Valid @RequestBody FinalizarEntrenamientoRequest request) {
		return entrenamientoService.finalizar(IdentidadDelToken.alumnoId(jwt), entrenamientoId, request);
	}

	@GetMapping
	@Operation(summary = "Mi historial de entrenamientos",
			description = "Entrenamientos de los últimos 90 días, del más reciente al más viejo, paginados. Cada "
					+ "uno trae sus series ordenadas por su posición en la sesión y la versión de la rutina con "
					+ "la que se hizo.")
	@ApiResponse(responseCode = "200", description = "Página del historial")
	@ApiResponse(responseCode = "400",
			description = "Parámetro inválido: página fuera de 0 a 1000 o tamaño fuera de 1 a 50",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public EntrenamientosPaginaResponse historial(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Número de página, de 0 a " + EntrenamientoService.PAGINA_MAXIMA)
			@RequestParam(defaultValue = "0") @Min(0) @Max(EntrenamientoService.PAGINA_MAXIMA) int page,
			@Parameter(description = "Entrenamientos por página, de 1 a " + EntrenamientoService.TAMANIO_MAXIMO)
			@RequestParam(defaultValue = "20") @Min(1) @Max(EntrenamientoService.TAMANIO_MAXIMO) int size) {
		return entrenamientoService.historial(IdentidadDelToken.alumnoId(jwt), page, size);
	}

	/** 201 si el recurso se creó recién; 200 si ya existía para el alumno y se devolvió tal cual. */
	private static <T> ResponseEntity<T> respuesta(ResultadoDeAlta<T> resultado) {
		return ResponseEntity.status(resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(resultado.recurso());
	}
}
