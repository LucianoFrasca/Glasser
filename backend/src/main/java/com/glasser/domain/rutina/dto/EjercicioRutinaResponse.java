package com.glasser.domain.rutina.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ejercicio planificado de un día")
public record EjercicioRutinaResponse(
		@Schema(description = "Id del ejercicio dentro de esta versión; es estable y es el que referencian los entrenamientos")
		UUID id,
		@Schema(description = "Id del ejercicio en el catálogo") UUID ejercicioId,
		@Schema(example = "Press de banca plano con barra") String nombre,
		@Schema(example = "Pecho") String grupoMuscular,
		int series,
		int repeticionesMin,
		int repeticionesMax,
		int descansoSegundos,
		@Schema(nullable = true, description = "null si el coach no sugiere carga") BigDecimal cargaSugeridaKg,
		boolean pideRir,
		@Schema(nullable = true) String nota) {
}
