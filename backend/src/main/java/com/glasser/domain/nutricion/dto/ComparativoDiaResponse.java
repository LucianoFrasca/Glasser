package com.glasser.domain.nutricion.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Asignado contra consumido del día en kcal, proteínas, carbohidratos y grasas")
public record ComparativoDiaResponse(
		@Schema(nullable = true, description = "Totales del día del plan de esa fecha; null si el plan no tiene ese "
				+ "día o todavía no existía") MacrosResponse asignado,
		@Schema(description = "Suma de lo consumido en las comidas registradas del día. Las comidas LIBRE cuentan como "
				+ "registradas pero no suman") MacrosResponse consumido) {
}
