package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.time.LocalDate;

public record EventoActividadExportado(String tipo, Instant ocurridoEn, LocalDate fechaLocal) {
}
