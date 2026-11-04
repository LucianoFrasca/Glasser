package com.glasser.config;

import java.nio.file.Path;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración de las fotos de progreso.
 *
 * @param directorio                carpeta donde se guardan los JPEG; en el despliegue tiene que ser un volumen persistente
 *                                  ({@code PROGRESO_DIRECTORIO})
 * @param huerfanosAntiguedadMinutos un archivo sin fila en la base solo se borra si tiene más de estos minutos: una subida
 *                                  en curso guarda el archivo segundos antes de insertar la fila
 * @param huerfanosBarridoMinutos   cada cuántos minutos corre el barrido de archivos huérfanos (el primero, un minuto
 *                                  después de arrancar)
 */
@Validated
@ConfigurationProperties(prefix = "glasser.progreso")
public record ProgresoProperties(
		@NotNull Path directorio,
		@DefaultValue("60") @Min(5) int huerfanosAntiguedadMinutos,
		@DefaultValue("360") @Min(1) int huerfanosBarridoMinutos) {
}
