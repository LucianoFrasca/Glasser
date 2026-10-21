package com.glasser.domain.ejercicio.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Grupo muscular del catálogo")
public record GrupoMuscularResponse(
		UUID id,
		@Schema(example = "Bíceps") String nombre) {
}
