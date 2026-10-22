package com.glasser.domain.entrenamiento.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Serie registrada en un entrenamiento")
public record SerieResponse(
		UUID id,
		@Schema(description = "Ejercicio del catálogo que se hizo realmente") UUID ejercicioId,
		@Schema(nullable = true, description = "Ejercicio planificado al que corresponde o que reemplaza; "
				+ "null si es un ejercicio extra") UUID ejercicioRutinaId,
		@Schema(description = "Posición dentro de la sesión") int orden,
		@Schema(example = "80.50") BigDecimal pesoKg,
		int repeticiones,
		@Schema(nullable = true, description = "null si no se registró; no es lo mismo que 0") Integer rir,
		Instant realizadaEn) {
}
