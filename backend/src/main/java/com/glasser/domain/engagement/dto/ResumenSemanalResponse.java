package com.glasser.domain.engagement.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Resumen de una semana cerrada del alumno. Desde 2 días después del cierre es una foto que no cambia aunque lleguen
 * registros de esa semana; antes se recalcula en cada lectura. La variación de peso se calcula siempre al leer.
 */
public record ResumenSemanalResponse(
		@Schema(description = "Lunes de la semana, AAAA-MM-DD, en la zona horaria del alumno") LocalDate semanaInicio,
		@Schema(description = "Domingo de la semana, AAAA-MM-DD") LocalDate semanaFin,
		@Schema(description = "Entrenamientos finalizados en la semana") int entrenamientos,
		@Schema(description = "Series registradas en esos entrenamientos") int series,
		@Schema(description = "Suma de peso por repeticiones de esas series, en kg; 0 si no entrenó") BigDecimal volumenKg,
		@Schema(description = "Comidas registradas en la semana, de cualquier modalidad") int comidasRegistradas,
		@Schema(description = "Comidas que el plan vigente al calcular el resumen asigna en los 7 días; 0 si no hay plan")
		int comidasAsignadas,
		@Schema(description = "Registradas sobre asignadas, entre 0 y 1 con 2 decimales; null si no hay comidas asignadas",
				nullable = true) Double adherenciaAlimentaria,
		@Schema(description = "Días de racha al domingo de esa semana (D-157)") int rachaAlCierre,
		@Schema(description = "Último peso de la semana menos el último anterior a ella, en kg, calculado en cada lectura "
				+ "con los pesos actuales; null si la semana no tiene peso o no había uno previo", nullable = true) BigDecimal variacionPesoKg,
		@Schema(description = "Cuándo se calculó la foto: el instante de la lectura mientras la semana no se guardó, y "
				+ "el de la primera lectura desde el miércoles siguiente al cierre") Instant calculadoEn) {
}
