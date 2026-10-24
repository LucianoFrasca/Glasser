package com.glasser.domain.nutricion.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** El plan completo: cada guardado reemplaza al anterior creando una versión nueva. */
@Schema(description = "Plan de alimentación completo del alumno. Lista los días de la semana que tienen plan; "
		+ "un día que no se incluye queda sin plan. Tiene que haber al menos un día con al menos una comida.")
public record GuardarPlanAlimentacionRequest(
		@NotNull(message = "Armá al menos un día.")
		@Size(min = LimitesPlanAlimentacion.DIAS_MIN, max = LimitesPlanAlimentacion.DIAS_MAX,
				message = "El plan tiene que tener entre {min} y {max} días.")
		List<@NotNull(message = "Hay un día vacío en la lista.") @Valid DiaPlanRequest> dias) {
}
