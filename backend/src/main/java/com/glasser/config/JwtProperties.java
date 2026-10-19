package com.glasser.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración de los tokens. El secreto viene de la variable de entorno {@code JWT_SECRET} y no
 * tiene default: si falta o es corto, la app no arranca. HS256 pide al menos 32 caracteres (256 bits).
 */
@Validated
@ConfigurationProperties(prefix = "glasser.jwt")
public record JwtProperties(
		@NotBlank @Size(min = 32) String secret,
		@Min(1) long accessTtlMinutes,
		@Min(1) long refreshTtlDays) {
}
