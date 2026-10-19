package com.glasser.shared.error;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Formato único de error de la API.
 *
 * @param codigo   identificador estable y legible por máquina (para que Android decida qué mostrar)
 * @param mensaje  texto en español pensado para mostrarse al usuario
 * @param detalles errores de validación por campo; vacío cuando no aplica
 */
@Schema(description = "Formato único de error de la API")
public record ApiError(
		@Schema(example = "VALIDACION") String codigo,
		@Schema(example = "Hay datos que no son válidos.") String mensaje,
		List<DetalleCampo> detalles) {

	/**
	 * Error de validación de un campo del request.
	 */
	public record DetalleCampo(
			@Schema(example = "email") String campo,
			@Schema(example = "no puede estar vacío") String mensaje) {
	}

	public static ApiError sinDetalles(String codigo, String mensaje) {
		return new ApiError(codigo, mensaje, List.of());
	}
}
