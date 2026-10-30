package com.glasser.domain.progreso.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** Peso del día. La fecha va en la URL; el id lo genera el dispositivo (D-10). */
public record RegistroPesoRequest(
		@NotNull @Schema(description = "UUID generado en el dispositivo; sirve de clave de idempotencia") UUID id,
		@NotNull @DecimalMin(LimitesProgreso.KG_MIN) @DecimalMax(LimitesProgreso.KG_MAX)
		@Schema(description = "Kilos, de 20 a 500 y con a lo sumo 1 decimal (72 o 72.5)", example = "72.5") BigDecimal kg) {
}
