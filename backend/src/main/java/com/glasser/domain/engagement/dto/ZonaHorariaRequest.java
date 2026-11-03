package com.glasser.domain.engagement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ZonaHorariaRequest(
		@NotBlank @Size(max = 64) @Schema(description = "Zona horaria IANA del dispositivo", example = "America/Santiago") String zona) {
}
