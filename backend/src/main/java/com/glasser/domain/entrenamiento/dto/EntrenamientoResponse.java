package com.glasser.domain.entrenamiento.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.entrenamiento.entity.EstadoEntrenamiento;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Sesión de entrenamiento con sus series, ordenadas por su posición en la sesión")
public record EntrenamientoResponse(
		UUID id,
		@Schema(description = "Día de la rutina que se entrenó") UUID diaRutinaId,
		@Schema(example = "2", description = "Número de la versión de la rutina con la que se hizo, aunque el "
				+ "coach la haya reemplazado después") int versionRutina,
		EstadoEntrenamiento estado,
		Instant iniciadoEn,
		@Schema(nullable = true, description = "null mientras está EN_CURSO") Instant finalizadoEn,
		List<SerieResponse> series) {
}
