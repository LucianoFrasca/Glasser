package com.glasser.domain.cuenta.dto;

import java.util.List;

public record DiaRutinaExportado(String nombre, int orden, List<EjercicioRutinaExportado> ejercicios) {
}
