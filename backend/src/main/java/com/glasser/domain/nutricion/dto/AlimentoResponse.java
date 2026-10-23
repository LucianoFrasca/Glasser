package com.glasser.domain.nutricion.dto;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.FuenteAlimento;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Alimento con sus porciones")
public record AlimentoResponse(
		UUID id,
		@Schema(example = "Queso cremoso") String nombre,
		@Schema(nullable = true, example = "La Serenísima") String marca,
		@Schema(nullable = true, example = "7790742001234") String codigoBarras,
		FuenteAlimento fuente,
		@Schema(description = "Porciones del alimento; la base va primero") List<PorcionResponse> porciones) {
}
