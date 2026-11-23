package com.glasser.domain.cuenta.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record SerieExportada(
		int orden,
		String ejercicio,
		BigDecimal pesoKg,
		int repeticiones,
		@Schema(description = "null si no se registró") Integer rir,
		Instant realizadaEn) {
}
