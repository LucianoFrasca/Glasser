package com.glasser.domain.cuenta.dto;

import java.util.List;

public record ComidaPlanificadaExportada(String nombre, int orden, List<AlimentoExportado> alimentos) {
}
