package com.glasser.domain.rutina.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Un día de la rutina con sus ejercicios. El orden de la lista es el orden de ejecución.")
public record DiaRutinaRequest(
		@Schema(example = "Día 1 - Pecho y tríceps",
				description = "Único dentro de la rutina, sin distinguir mayúsculas")
		@NotBlank(message = "Poné un nombre al día.")
		@Size(max = LimitesRutina.NOMBRE_DIA_MAX, message = "El nombre del día no puede pasar de {max} caracteres.")
		@Pattern(regexp = LimitesRutina.SIN_CARACTERES_DE_CONTROL, message = "El nombre del día tiene caracteres no permitidos.")
		String nombre,
		@NotNull(message = "Cada día necesita al menos un ejercicio.")
		@Size(min = LimitesRutina.EJERCICIOS_POR_DIA_MIN, max = LimitesRutina.EJERCICIOS_POR_DIA_MAX,
				message = "Cada día tiene que tener entre {min} y {max} ejercicios.")
		List<@NotNull(message = "Hay un ejercicio vacío en la lista.") @Valid EjercicioRutinaRequest> ejercicios) {
}
