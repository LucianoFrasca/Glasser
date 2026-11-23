package com.glasser.domain.cuenta.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PesoExportado(LocalDate fecha, BigDecimal kg) {
}
