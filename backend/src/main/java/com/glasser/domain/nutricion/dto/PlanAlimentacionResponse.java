package com.glasser.domain.nutricion.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/** Una versión del plan de alimentación con sus días en orden de semana (lunes a domingo). */
@Schema(description = "Versión del plan de alimentación de un alumno")
public record PlanAlimentacionResponse(
		@Schema(description = "Id de la versión: lo ejecutado (registro de comidas) apunta a ella") UUID versionId,
		@Schema(example = "2", description = "Número de la versión: 1 la primera vez, +1 por cada guardado") int version,
		@Schema(description = "Momento en que esta versión empezó a regir") Instant fechaInicio,
		List<DiaPlanResponse> dias) {
}
