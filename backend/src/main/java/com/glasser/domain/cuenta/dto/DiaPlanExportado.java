package com.glasser.domain.cuenta.dto;

import java.util.List;

import com.glasser.domain.nutricion.dto.MacrosResponse;

public record DiaPlanExportado(String diaSemana, MacrosResponse totales, List<ComidaPlanificadaExportada> comidas) {
}
