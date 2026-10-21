package com.glasser.domain.rutina.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Una versión de la rutina con sus días y ejercicios, todo en el orden en que se ejecuta. */
@Schema(description = "Versión de la rutina de un alumno")
public record RutinaResponse(
		@Schema(example = "2", description = "Número de la versión: 1 la primera vez, +1 por cada guardado") int version,
		@Schema(description = "Momento en que esta versión empezó a regir") Instant fechaInicio,
		List<DiaRutinaResponse> dias) {
}
