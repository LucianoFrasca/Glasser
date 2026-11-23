package com.glasser.domain.cuenta.repository;

import java.time.LocalDate;
import java.util.UUID;

/** Un registro de comida tal como está guardado, sin sus alimentos ni sus macros. */
public record RegistroComidaGuardado(UUID id, LocalDate fecha, String comida, String modalidad,
		String descripcionLibre) {
}
