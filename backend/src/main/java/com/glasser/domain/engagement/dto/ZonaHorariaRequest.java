package com.glasser.domain.engagement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ZonaHorariaRequest(
		@NotBlank @Schema(description = "Zona horaria IANA del dispositivo", example = "America/Santiago") String zona) {
}
