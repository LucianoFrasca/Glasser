package com.glasser.domain.rutina.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** La rutina completa: cada guardado reemplaza a la anterior creando una versión nueva. */
@Schema(description = "Rutina completa del alumno. El orden de la lista es el orden de los días.")
public record GuardarRutinaRequest(
		@NotNull(message = "Armá al menos un día.")
		@Size(min = LimitesRutina.DIAS_MIN, max = LimitesRutina.DIAS_MAX,
				message = "La rutina tiene que tener entre {min} y {max} días.")
		List<@NotNull(message = "Hay un día vacío en la lista.") @Valid DiaRutinaRequest> dias) {
}
