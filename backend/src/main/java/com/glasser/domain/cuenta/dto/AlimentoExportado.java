package com.glasser.domain.cuenta.dto;

import java.math.BigDecimal;

import com.glasser.domain.nutricion.dto.MacrosResponse;

/** Un alimento con su porción y los macros calculados como cantidad × macros de la porción. */
public record AlimentoExportado(String alimento, String porcion, BigDecimal cantidad, MacrosResponse macros) {
}
