package com.glasser.domain.ejercicio.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ejercicio del catálogo")
public record EjercicioResponse(
		UUID id,
		@Schema(example = "Curl de bíceps parado con barra") String nombre,
		GrupoMuscularResponse grupoMuscular) {
}
