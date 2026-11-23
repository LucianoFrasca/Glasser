package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

public record VersionRutinaExportada(
		int numero,
		Instant fechaInicio,
		@Schema(description = "null mientras la versión está vigente") Instant fechaFin,
		List<DiaRutinaExportado> dias) {
}
