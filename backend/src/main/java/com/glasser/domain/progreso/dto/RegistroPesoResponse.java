package com.glasser.domain.progreso.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RegistroPesoResponse(UUID id, LocalDate fecha, BigDecimal kg) {
}
