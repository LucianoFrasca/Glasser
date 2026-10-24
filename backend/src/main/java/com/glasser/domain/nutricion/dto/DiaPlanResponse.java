package com.glasser.domain.nutricion.dto;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.DiaSemana;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Día de la semana del plan")
public record DiaPlanResponse(
		@Schema(description = "Estable dentro de la versión") UUID id,
		DiaSemana diaSemana,
		@Schema(description = "Suma de los macros de todos los alimentos del día; en 0 si el día no tiene comidas")
		MacrosResponse totales,
		List<ComidaPlanificadaResponse> comidas) {
}
