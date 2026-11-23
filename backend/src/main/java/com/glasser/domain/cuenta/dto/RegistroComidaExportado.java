package com.glasser.domain.cuenta.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.dto.MacrosResponse;
import io.swagger.v3.oas.annotations.media.Schema;

public record RegistroComidaExportado(
		UUID id,
		LocalDate fecha,
		String comida,
		String modalidad,
		@Schema(description = "Texto de una comida LIBRE; null en las demás") String descripcionLibre,
		@Schema(description = "Alimentos comidos; vacío en una comida LIBRE") List<AlimentoExportado> alimentos,
		@Schema(description = "Total de la comida; null en una comida LIBRE (no es 0)") MacrosResponse macros) {
}
