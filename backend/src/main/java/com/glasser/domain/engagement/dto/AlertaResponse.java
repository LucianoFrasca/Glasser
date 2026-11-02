package com.glasser.domain.engagement.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.glasser.domain.engagement.entity.AlertaInactividad;
import com.glasser.domain.engagement.entity.EstadoAlerta;
import com.glasser.domain.engagement.entity.TipoAlerta;
import io.swagger.v3.oas.annotations.media.Schema;

/** Alerta del coach sobre un alumno. No lleva datos de salud: solo el motivo y la semana. */
public record AlertaResponse(
		UUID id,
		@Schema(description = "INACTIVIDAD (3 o más días sin entrenar ni comer), SIN_ENTRENAR (sin entrenamientos desde "
				+ "el jueves de la semana en curso) o RACHA_PERDIDA (se cortó una racha de al menos 3 días)") TipoAlerta tipo,
		@Schema(description = "ABIERTA hasta que el coach la marca vista") EstadoAlerta estado,
		@Schema(description = "Lunes de la semana de la alerta, AAAA-MM-DD, en la zona horaria del alumno. En "
				+ "RACHA_PERDIDA es la semana de la última actividad de la racha") LocalDate semanaInicio,
		Instant creadaEn,
		@Schema(nullable = true) Instant vistaEn,
		@Schema(description = "INACTIVIDAD: días sin actividad al generarla. RACHA_PERDIDA: días de la racha que se cortó. "
				+ "SIN_ENTRENAR: null", nullable = true) Integer valor) {

	public static AlertaResponse de(AlertaInactividad alerta) {
		return new AlertaResponse(alerta.getId(), alerta.getTipo(), alerta.getEstado(), alerta.getSemanaInicio(),
				alerta.getCreadaEn(), alerta.getVistaEn(), alerta.getValor());
	}
}
