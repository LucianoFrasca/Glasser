package com.glasser.domain.ejercicio.controller;

import java.util.List;
import java.util.UUID;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.ejercicio.dto.EjerciciosPaginaResponse;
import com.glasser.domain.ejercicio.dto.GrupoMuscularResponse;
import com.glasser.domain.ejercicio.service.EjercicioService;
import com.glasser.shared.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Ejercicios")
public class EjercicioController {

	private final EjercicioService ejercicioService;

	public EjercicioController(EjercicioService ejercicioService) {
		this.ejercicioService = ejercicioService;
	}

	@GetMapping("/grupos-musculares")
	@Operation(summary = "Grupos musculares del catálogo",
			description = "Lista completa ordenada por nombre. La leen el coach y el alumno.",
			security = @SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER))
	@ApiResponse(responseCode = "200", description = "Grupos musculares")
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public List<GrupoMuscularResponse> gruposMusculares() {
		return ejercicioService.listarGruposMusculares();
	}

	@GetMapping("/ejercicios")
	@Operation(summary = "Buscar ejercicios del catálogo",
			description = "Catálogo de solo lectura, ordenado por nombre y paginado. Los dos filtros son "
					+ "opcionales y se pueden combinar. La búsqueda por texto no distingue mayúsculas ni "
					+ "acentos. Si el grupo muscular no existe, la página viene vacía. La leen el coach y "
					+ "el alumno.",
			security = @SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER))
	@ApiResponse(responseCode = "200", description = "Página de ejercicios")
	@ApiResponse(responseCode = "400",
			description = "Parámetro inválido: página fuera de 0 a 1000, tamaño fuera de 1 a 50, texto de más de 100 "
					+ "caracteres o grupoMuscularId que no es un UUID",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public EjerciciosPaginaResponse ejercicios(
			@Parameter(description = "Texto a buscar dentro del nombre, por ejemplo \"biceps\"")
			@RequestParam(required = false) @Size(max = 100) String q,
			@Parameter(description = "Id del grupo muscular por el que filtrar")
			@RequestParam(required = false) UUID grupoMuscularId,
			@Parameter(description = "Número de página, de 0 a " + EjercicioService.PAGINA_MAXIMA)
			@RequestParam(defaultValue = "0") @Min(0) @Max(EjercicioService.PAGINA_MAXIMA) int page,
			@Parameter(description = "Ejercicios por página, de 1 a " + EjercicioService.TAMANIO_MAXIMO)
			@RequestParam(defaultValue = "20") @Min(1) @Max(EjercicioService.TAMANIO_MAXIMO) int size) {
		return ejercicioService.buscar(q, grupoMuscularId, page, size);
	}
}
