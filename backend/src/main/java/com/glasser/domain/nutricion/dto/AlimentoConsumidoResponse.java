package com.glasser.domain.nutricion.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Alimento que el alumno comió en una comida")
public record AlimentoConsumidoResponse(
		UUID alimentoId,
		@Schema(example = "Pechuga de pollo") String nombre,
		String marca,
		UUID porcionId,
		@Schema(example = "1 filete (120 g)") String porcionDescripcion,
		@Schema(example = "120.00") BigDecimal porcionGramos,
		@Schema(example = "1.50", description = "Cantidad de porciones") BigDecimal cantidad,
		@Schema(description = "cantidad × macros de la porción") MacrosResponse macros) {
}
