package com.glasser.domain.alumno.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Edición de un alumno por su coach. Solo las restricciones de salud son editables acá: el nombre y
 * el email son datos de la cuenta del alumno y quedan fuera de esta parte.
 */
@Schema(description = "Edición de las restricciones de salud del alumno")
public record EditarAlumnoRequest(
		@Schema(description = "Restricciones de salud; null o vacío las borra", example = "Hernia de disco L4-L5")
		@Size(max = 4000) String restriccionesSalud) {
}
