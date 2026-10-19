package com.glasser.domain.auth.dto;

import com.glasser.shared.validation.MaxBytesUtf8;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Credenciales para iniciar sesión")
public record LoginRequest(
		@Schema(example = "lucia@ejemplo.com")
		@NotBlank @Email @Size(max = 254) String email,
		@NotBlank @Size(max = 72) @MaxBytesUtf8(72) String password) {
}
