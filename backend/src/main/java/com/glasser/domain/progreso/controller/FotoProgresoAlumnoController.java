package com.glasser.domain.progreso.controller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.FotoProgresoResponse;
import com.glasser.domain.progreso.service.FotoProgresoService;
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
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Fotos de progreso del propio alumno. El {@code alumnoId} sale siempre del access token. El coach no las
 * ve: no hay ruta para él.
 */
@RestController
@RequestMapping("/api/alumno/fotos-progreso")
@Tag(name = "Fotos de progreso (alumno)",
		description = "Fotos libres con fecha del alumno autenticado. Son datos de salud: exigen el consentimiento "
				+ "aceptado y solo las ve el propio alumno. La subida es idempotente por el id del dispositivo.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class FotoProgresoAlumnoController {

	private final FotoProgresoService fotoService;

	public FotoProgresoAlumnoController(FotoProgresoService fotoService) {
		this.fotoService = fotoService;
	}

	@PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(summary = "Subir una foto de progreso",
			description = "Multipart con la parte archivo (JPEG o PNG, hasta 5 MB y 4000 px por lado) y el campo "
					+ "fecha (AAAA-MM-DD). El servidor valida el contenido real, la re-codifica siempre a JPEG (sin "
					+ "EXIF ni GPS) y la guarda con un nombre propio. El id lo genera el dispositivo: si ya existe "
					+ "para este alumno responde 200 con sus metadatos y no guarda el archivo de nuevo. El pedido "
					+ "tiene que llevar Content-Length (sin él, 411). Hasta 100 fotos por alumno.")
	@ApiResponse(responseCode = "201", description = "Foto creada")
	@ApiResponse(responseCode = "200", description = "El id ya existía para este alumno: se devuelven sus metadatos")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos (código VALIDACION): no es una imagen JPEG o PNG válida, un lado pasa de "
					+ "4000 px, falta el archivo o la fecha, o la fecha está en el futuro o es anterior a 2020",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404",
			description = "El id es de otro alumno o la cuenta está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "409",
			description = "CONSENTIMIENTO_REQUERIDO (falta aceptar el consentimiento) o LIMITE_DE_FOTOS (ya hay 100)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "411", description = "Falta el Content-Length (código LARGO_REQUERIDO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "413",
			description = "La foto pesa más de 5 MB (códigos FOTO_DEMASIADO_GRANDE o CUERPO_DEMASIADO_GRANDE)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<FotoProgresoResponse> subir(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestPart("archivo") MultipartFile archivo,
			@Parameter(description = "Fecha de la foto, AAAA-MM-DD")
			@RequestParam("fecha") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
		ResultadoDeAlta<FotoProgresoResponse> resultado = fotoService.subir(IdentidadDelToken.alumnoId(jwt), id, fecha,
				bytesDe(archivo));
		return ResponseEntity.status(resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(resultado.recurso());
	}

	@GetMapping
	@Operation(summary = "Mis fotos de progreso",
			description = "Metadatos (id, fecha, creadoEn) de las fotos del alumno, la más reciente primero. No hay "
					+ "rutas: cada archivo se descarga por su id.")
	@ApiResponse(responseCode = "200", description = "Fotos del alumno, posiblemente vacío")
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public List<FotoProgresoResponse> listar(@AuthenticationPrincipal Jwt jwt) {
		return fotoService.listar(IdentidadDelToken.alumnoId(jwt));
	}

	@GetMapping("/{id}/archivo")
	@Operation(summary = "Descargar una foto",
			description = "El JPEG de la foto. Siempre responde image/jpeg, con Cache-Control: private, no-store y "
					+ "X-Content-Type-Options: nosniff.")
	@ApiResponse(responseCode = "200", description = "El JPEG",
			content = @Content(mediaType = MediaType.IMAGE_JPEG_VALUE, schema = @Schema(type = "string", format = "binary")))
	@ApiResponse(responseCode = "404", description = "La foto no existe o es de otro alumno (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<byte[]> descargar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		byte[] jpeg = fotoService.archivo(IdentidadDelToken.alumnoId(jwt), id);
		return ResponseEntity.ok()
				.contentType(MediaType.IMAGE_JPEG)
				.cacheControl(CacheControl.noStore().cachePrivate())
				.header("X-Content-Type-Options", "nosniff")
				.header(HttpHeaders.CONTENT_DISPOSITION, "inline")
				.body(jpeg);
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Borrar una foto",
			description = "Borra los metadatos y el archivo. Si la foto ya no existe responde 404: un reintento de un "
					+ "borrado que ya se hizo también lo recibe.")
	@ApiResponse(responseCode = "204", description = "Foto borrada")
	@ApiResponse(responseCode = "404", description = "La foto no existe o es de otro alumno (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<Void> borrar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		fotoService.borrar(IdentidadDelToken.alumnoId(jwt), id);
		return ResponseEntity.noContent().build();
	}

	private static byte[] bytesDe(MultipartFile archivo) {
		try {
			return archivo.getBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException("No se pudo leer la foto subida", e);
		}
	}
}
