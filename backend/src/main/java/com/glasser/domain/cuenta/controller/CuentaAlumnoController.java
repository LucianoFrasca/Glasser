package com.glasser.domain.cuenta.controller;

import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.cuenta.dto.ExportacionAlumnoResponse;
import com.glasser.domain.cuenta.service.EliminacionAlumnoService;
import com.glasser.domain.cuenta.service.ExportacionAlumnoService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exportación y eliminación de la cuenta del propio alumno (RNF-29). El {@code alumnoId} sale siempre del access
 * token. Ninguna de las dos exige el consentimiento. El coach no tiene ruta para esto.
 */
@RestController
@RequestMapping("/api/alumno")
@Tag(name = "Cuenta (alumno)",
		description = "El alumno autenticado se lleva todos sus datos o elimina su cuenta. No exigen el consentimiento.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class CuentaAlumnoController {

	private final ExportacionAlumnoService exportacionService;
	private final EliminacionAlumnoService eliminacionService;
	private final JsonMapper jsonMapper;

	public CuentaAlumnoController(ExportacionAlumnoService exportacionService,
			EliminacionAlumnoService eliminacionService, JsonMapper jsonMapper) {
		this.exportacionService = exportacionService;
		this.eliminacionService = eliminacionService;
		this.jsonMapper = jsonMapper;
	}

	@GetMapping(path = "/exportacion", produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "Exportar mis datos",
			description = "Todos los datos del alumno en un JSON indentado, para descargar: cuenta (sin contraseña ni "
					+ "tokens), consentimiento, restricción de salud, rutina y plan con todas sus versiones, entrenamientos "
					+ "con sus series, registros de comida, pesos, nombres de archivo de las fotos (sin su contenido), "
					+ "eventos de actividad, alertas y resúmenes semanales. Responde con Cache-Control: no-store y "
					+ "Content-Disposition: attachment; filename=\"glasser-datos-AAAA-MM-DD.json\".")
	@ApiResponse(responseCode = "200", description = "Los datos del alumno",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ExportacionAlumnoResponse.class)))
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe o está dada de baja (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<byte[]> exportar(@AuthenticationPrincipal Jwt jwt) {
		ExportacionAlumnoResponse exportacion = exportacionService.exportar(IdentidadDelToken.alumnoId(jwt));
		byte[] cuerpo = jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(exportacion)
				.getBytes(StandardCharsets.UTF_8);
		String archivo = "glasser-datos-" + exportacion.generadoEn().atZone(ZoneOffset.UTC).toLocalDate() + ".json";
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_JSON)
				.cacheControl(CacheControl.noStore())
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(archivo).build().toString())
				.body(cuerpo);
	}

	@DeleteMapping("/cuenta")
	@Operation(summary = "Eliminar mi cuenta",
			description = "Borra de forma definitiva y atómica al alumno y todos sus datos: registros, rutina, plan, "
					+ "pesos, fotos (también los archivos), alertas, resúmenes y sesiones. No se puede deshacer. Los "
					+ "tokens que ya emitió dejan de servir para operar porque la cuenta no existe más.")
	@ApiResponse(responseCode = "204", description = "Cuenta eliminada")
	@ApiResponse(responseCode = "404", description = "La cuenta del alumno no existe (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public ResponseEntity<Void> eliminar(@AuthenticationPrincipal Jwt jwt) {
		UUID alumnoId = IdentidadDelToken.alumnoId(jwt);
		eliminacionService.eliminar(alumnoId);
		return ResponseEntity.noContent().build();
	}
}
