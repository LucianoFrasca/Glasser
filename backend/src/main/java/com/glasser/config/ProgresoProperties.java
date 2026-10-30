package com.glasser.config;

import java.nio.file.Path;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración de las fotos de progreso.
 *
 * @param directorio carpeta donde se guardan los JPEG; en el despliegue tiene que ser un volumen persistente
 *                   ({@code PROGRESO_DIRECTORIO})
 */
@Validated
@ConfigurationProperties(prefix = "glasser.progreso")
public record ProgresoProperties(@NotNull Path directorio) {
}
