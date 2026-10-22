package com.glasser.domain.entrenamiento.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Página del historial de entrenamientos de los últimos 90 días, del más reciente al más viejo")
public record EntrenamientosPaginaResponse(
		List<EntrenamientoResponse> contenido,
		@Schema(description = "Número de página, desde 0", example = "0") int pagina,
		@Schema(description = "Tamaño de página pedido", example = "20") int tamanio,
		@Schema(description = "Cantidad total de entrenamientos en la ventana de 90 días", example = "12") long totalElementos,
		@Schema(description = "Cantidad total de páginas", example = "1") int totalPaginas) {
}
