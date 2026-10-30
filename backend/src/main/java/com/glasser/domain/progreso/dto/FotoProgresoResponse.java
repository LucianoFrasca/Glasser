package com.glasser.domain.progreso.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Metadatos de una foto. No expone la ubicación del archivo: se descarga por su id. */
public record FotoProgresoResponse(UUID id, LocalDate fecha, Instant creadoEn) {
}
