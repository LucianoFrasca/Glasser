package com.glasser.domain.entrenamiento.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Inicio de una sesión de entrenamiento. La versión de la rutina no se manda: el servidor "
		+ "la deriva del día.")
public record IniciarEntrenamientoRequest(
		@Schema(description = "UUID generado en el dispositivo. Si ya existe para este alumno, la respuesta es "
				+ "la sesión existente (200) y no se crea otra")
		@NotNull(message = "Falta el identificador del entrenamiento.")
		UUID id,
		@Schema(description = "Día de la rutina del alumno que se entrena. Puede ser de una versión ya cerrada: "
				+ "una sesión hecha sin conexión con la versión anterior se sincroniza igual")
		@NotNull(message = "Elegí el día que vas a entrenar.")
		UUID diaRutinaId,
		@Schema(description = "Momento en que el alumno empezó. No puede estar más de 5 minutos en el futuro")
		@NotNull(message = "Indicá cuándo empezó el entrenamiento.")
		Instant iniciadoEn) {
}
