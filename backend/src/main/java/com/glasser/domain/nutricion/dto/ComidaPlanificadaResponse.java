package com.glasser.domain.nutricion.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Comida de un día del plan")
public record ComidaPlanificadaResponse(
		@Schema(description = "Estable dentro de la versión") UUID id,
		String nombre,
		List<AlimentoPlanificadoResponse> alimentos) {
}
