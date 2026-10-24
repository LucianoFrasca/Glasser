package com.glasser.domain.nutricion.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** Calorías y macros calculados, nunca null: en un alimento son {@code cantidad × macros de la porción}. */
@Schema(description = "Calorías y macros calculados, con 2 decimales")
public record MacrosResponse(
		@Schema(example = "225.00") BigDecimal kcal,
		@Schema(example = "15.75") BigDecimal proteinas,
		@Schema(example = "45.00") BigDecimal carbohidratos,
		@Schema(example = "12.00") BigDecimal grasas) {
}
