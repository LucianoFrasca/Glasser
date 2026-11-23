package com.glasser.domain.cuenta.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ResumenSemanalExportado(
		LocalDate semanaInicio,
		int entrenamientos,
		int series,
		BigDecimal volumenKg,
		int comidasRegistradas,
		int comidasAsignadas,
		int rachaAlCierre,
		Instant calculadoEn) {
}
