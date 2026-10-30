package com.glasser.domain.engagement.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/** Racha del alumno, con los días cortados en su zona horaria. */
public record RachaResponse(
		@Schema(description = "Días con actividad de la racha vigente; 0 si se cortó o todavía no empezó") int rachaActual,
		@Schema(description = "La racha más larga que tuvo, incluida la vigente") int rachaMaxima,
		@Schema(description = "Último día con entrenamiento o comida, AAAA-MM-DD en su zona; null si nunca hubo",
				nullable = true) LocalDate ultimaActividad,
		@Schema(description = "true si hay racha vigente y hoy todavía no hubo actividad") boolean enRiesgoHoy,
		@Schema(description = "Días con actividad desde el lunes de esta semana hasta hoy, en su zona") int diasActivosEstaSemana) {
}
