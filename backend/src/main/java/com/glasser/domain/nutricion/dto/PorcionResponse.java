package com.glasser.domain.nutricion.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Porción de un alimento. Los macros son los de la porción entera; los de una cantidad "
		+ "se calculan como cantidad × macros de la porción")
public record PorcionResponse(
		UUID id,
		@Schema(example = "100 g") String descripcion,
		@Schema(example = "100.00") BigDecimal gramos,
		@Schema(example = "250.00") BigDecimal kcal,
		@Schema(example = "10.50") BigDecimal proteinas,
		@Schema(example = "30.00") BigDecimal carbohidratos,
		@Schema(example = "8.00") BigDecimal grasas,
		@Schema(description = "true en la porción que se usa por defecto") boolean base) {
}
