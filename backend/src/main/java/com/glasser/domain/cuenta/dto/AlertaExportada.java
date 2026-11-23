package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.time.LocalDate;

public record AlertaExportada(String tipo, LocalDate semanaInicio, String estado, Instant creadaEn, Instant vistaEn,
		Integer valor) {
}
