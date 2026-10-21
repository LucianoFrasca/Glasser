package com.glasser.domain.ejercicio.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Página de ejercicios del catálogo, ordenados por nombre")
public record EjerciciosPaginaResponse(
		List<EjercicioResponse> contenido,
		@Schema(description = "Número de página, desde 0", example = "0") int pagina,
		@Schema(description = "Tamaño de página pedido", example = "20") int tamanio,
		@Schema(description = "Cantidad total de ejercicios que cumplen los filtros", example = "40") long totalElementos,
		@Schema(description = "Cantidad total de páginas", example = "2") int totalPaginas) {
}
