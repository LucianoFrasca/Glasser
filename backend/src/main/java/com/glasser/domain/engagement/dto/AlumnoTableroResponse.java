package com.glasser.domain.engagement.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/** Una fila del tablero del coach. No incluye peso ni otros datos de salud. */
public record AlumnoTableroResponse(
		UUID alumnoId,
		String nombre,
		@Schema(description = "Entrenamientos finalizados desde el lunes de esta semana, en la zona del alumno")
		int entrenamientosSemana,
		@Schema(description = "Comidas registradas esta semana (cualquier modalidad) sobre las que el plan vigente asigna "
				+ "de lunes a hoy, entre 0 y 1. null si no hay plan vigente o el plan no asigna comidas en esos días",
				nullable = true) Double adherenciaAlimentaria,
		@Schema(description = "Días de la racha vigente; 0 si se cortó o no empezó") int rachaActual,
		@Schema(description = "Último día con entrenamiento o comida, AAAA-MM-DD en la zona del alumno; null si nunca hubo",
				nullable = true) LocalDate ultimaActividad,
		@Schema(description = "true si pasaron 3 o más días sin actividad (si nunca hubo, desde que aceptó el consentimiento)")
		boolean inactivo,
		@Schema(description = "Alertas abiertas, de la más nueva a la más vieja") List<AlertaResponse> alertas) {
}
