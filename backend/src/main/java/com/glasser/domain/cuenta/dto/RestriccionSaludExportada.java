package com.glasser.domain.cuenta.dto;

import java.time.Instant;

/** La restricción de salud vigente que cargó el coach. */
public record RestriccionSaludExportada(String texto, Instant creadoEn) {
}
