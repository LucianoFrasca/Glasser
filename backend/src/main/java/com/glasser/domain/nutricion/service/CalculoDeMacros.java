package com.glasser.domain.nutricion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.glasser.domain.nutricion.dto.MacrosResponse;
import com.glasser.domain.nutricion.entity.PorcionAlimento;

/**
 * Regla 5: los macros solo se guardan en la porción del alimento; el resto se calcula como
 * {@code cantidad × macros de la porción}, con 2 decimales.
 */
final class CalculoDeMacros {

	private static final int ESCALA = 2;
	private static final BigDecimal CERO = BigDecimal.ZERO.setScale(ESCALA);

	static final MacrosResponse SIN_MACROS = new MacrosResponse(CERO, CERO, CERO, CERO);

	private CalculoDeMacros() {
	}

	static MacrosResponse macrosDe(PorcionAlimento porcion, BigDecimal cantidad) {
		return new MacrosResponse(multiplicar(cantidad, porcion.getKcal()), multiplicar(cantidad, porcion.getProteinas()),
				multiplicar(cantidad, porcion.getCarbohidratos()), multiplicar(cantidad, porcion.getGrasas()));
	}

	static MacrosResponse sumar(MacrosResponse a, MacrosResponse b) {
		return new MacrosResponse(a.kcal().add(b.kcal()), a.proteinas().add(b.proteinas()),
				a.carbohidratos().add(b.carbohidratos()), a.grasas().add(b.grasas()));
	}

	private static BigDecimal multiplicar(BigDecimal cantidad, BigDecimal macro) {
		return cantidad.multiply(macro).setScale(ESCALA, RoundingMode.HALF_UP);
	}
}
