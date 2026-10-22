package com.glasser.domain.entrenamiento.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Cierre de la sesión de entrenamiento")
public record FinalizarEntrenamientoRequest(
		@Schema(description = "Momento en que terminó. No puede ser anterior al inicio ni estar más de 5 minutos "
				+ "en el futuro")
		@NotNull(message = "Indicá cuándo terminó el entrenamiento.")
		Instant finalizadoEn) {
}
