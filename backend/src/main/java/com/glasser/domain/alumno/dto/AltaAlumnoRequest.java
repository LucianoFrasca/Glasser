package com.glasser.domain.alumno.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Alta de un alumno por su coach. El rol no viene del request: este endpoint siempre crea un ALUMNO. */
@Schema(description = "Datos para dar de alta e invitar a un alumno")
public record AltaAlumnoRequest(
		@Schema(example = "Juan Pérez")
		@NotBlank @Size(max = 100) @Pattern(regexp = "^[^\\p{Cc}]*$", message = "no puede tener caracteres de control") String nombre,
		@Schema(example = "juan@ejemplo.com")
		@NotBlank @Email @Size(max = 254) String email,
		@Schema(description = "Restricciones de salud, opcionales", example = "Hernia de disco L4-L5")
		@Size(max = 4000) String restriccionesSalud) {
}
