package com.glasser.domain.cuenta.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.glasser.domain.cuenta.dto.AlimentoExportado;
import com.glasser.domain.nutricion.dto.MacrosResponse;

/**
 * Una línea de alimento tal como está guardada: la cantidad y los macros de su porción. Los macros de la línea
 * no se guardan (regla 5): son {@code cantidad × macros de la porción}, con 2 decimales.
 */
public record LineaDeAlimento(String alimento, String porcion, BigDecimal cantidad, BigDecimal kcalPorcion,
		BigDecimal proteinasPorcion, BigDecimal carbohidratosPorcion, BigDecimal grasasPorcion) {

	private static final int ESCALA = 2;

	public MacrosResponse macros() {
		return new MacrosResponse(multiplicar(kcalPorcion), multiplicar(proteinasPorcion),
				multiplicar(carbohidratosPorcion), multiplicar(grasasPorcion));
	}

	public AlimentoExportado aExportado() {
		return new AlimentoExportado(alimento, porcion, cantidad, macros());
	}

	private BigDecimal multiplicar(BigDecimal macroDeLaPorcion) {
		return cantidad.multiply(macroDeLaPorcion).setScale(ESCALA, RoundingMode.HALF_UP);
	}
}
