package com.glasser.domain.auth.dto;

import com.glasser.shared.validation.MaxBytesUtf8;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Alta de un coach. El rol no viene del request: este endpoint siempre crea un COACH. */
@Schema(description = "Datos para crear la cuenta de un coach")
public record RegistroCoachRequest(
		@Schema(example = "Lucía Fernández")
		@NotBlank @Size(max = 100) @Pattern(regexp = "^[^\\p{Cc}]*$", message = "no puede tener caracteres de control") String nombre,
		@Schema(example = "lucia@ejemplo.com")
		@NotBlank @Email @Size(max = 254) String email,
		@Schema(description = "Entre 8 y 72 caracteres, sin reglas de composición")
		@NotBlank @Size(min = 8, max = 72) @MaxBytesUtf8(72) String password) {
}
