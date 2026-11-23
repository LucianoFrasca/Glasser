package com.glasser.domain.cuenta.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

public record EjercicioRutinaExportado(
		String ejercicio,
		int orden,
		int series,
		int repeticionesMin,
		int repeticionesMax,
		int descansoSegundos,
		@Schema(description = "null cuando el coach no sugiere carga") BigDecimal cargaSugeridaKg,
		boolean pideRir,
		String nota) {
}
