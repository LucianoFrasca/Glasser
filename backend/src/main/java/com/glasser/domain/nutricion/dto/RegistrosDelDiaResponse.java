package com.glasser.domain.nutricion.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Comidas que el alumno registró en una fecha y el comparativo del día")
public record RegistrosDelDiaResponse(
		LocalDate fecha,
		@Schema(description = "En el orden de las comidas del plan") List<RegistroComidaResponse> registros,
		ComparativoDiaResponse comparativo) {
}
