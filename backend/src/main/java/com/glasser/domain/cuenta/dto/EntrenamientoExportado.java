package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

public record EntrenamientoExportado(
		UUID id,
		String dia,
		int versionRutina,
		String estado,
		Instant iniciadoEn,
		@Schema(description = "null mientras la sesión está en curso") Instant finalizadoEn,
		List<SerieExportada> series) {
}
