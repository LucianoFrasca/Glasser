package com.glasser.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración del cliente de Open Food Facts. El host es fijo y sale de acá: ninguna URL ni host
 * viene del cliente de la API.
 *
 * @param baseUrl   host de Open Food Facts, por ejemplo {@code https://world.openfoodfacts.org}
 * @param timeoutMs tiempo máximo de conexión y de lectura; corto para no dejar colgado el pedido
 */
@Validated
@ConfigurationProperties(prefix = "glasser.open-food-facts")
public record OpenFoodFactsProperties(
		@Pattern(regexp = "https://.+|http://(127\\.0\\.0\\.1|localhost)(:\\d+)?(/.*)?",
				message = "tiene que ser https (http solo para localhost)") String baseUrl,
		@Min(100) long timeoutMs) {
}
