package com.glasser.domain.rutina.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Día de la rutina")
public record DiaRutinaResponse(
		UUID id,
		String nombre,
		List<EjercicioRutinaResponse> ejercicios) {
}
