package com.glasser.domain.nutricion.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Página de alimentos, ordenados por nombre")
public record AlimentosPaginaResponse(
		List<AlimentoResponse> contenido,
		@Schema(description = "Número de página, desde 0", example = "0") int pagina,
		@Schema(description = "Tamaño de página (fijo)", example = "50") int tamanio,
		@Schema(description = "Cantidad total de alimentos que cumplen la búsqueda", example = "120") long totalElementos,
		@Schema(description = "Cantidad total de páginas", example = "3") int totalPaginas) {
}
