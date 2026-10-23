package com.glasser.domain.nutricion.client;

import java.math.BigDecimal;

/**
 * Producto de Open Food Facts ya validado y saneado: nombre y marca sin caracteres de control y con los
 * límites de la base, y macros completos por 100 g dentro del rango permitido.
 */
public record ProductoExterno(
		String nombre,
		String marca,
		BigDecimal kcalPor100g,
		BigDecimal proteinasPor100g,
		BigDecimal carbohidratosPor100g,
		BigDecimal grasasPor100g) {
}
