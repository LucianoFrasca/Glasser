package com.glasser.domain.nutricion.dto;

import java.util.List;

import com.glasser.domain.nutricion.entity.DiaSemana;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Un día de la semana del plan con sus comidas. El orden de la lista de comidas es el orden "
		+ "en que se hacen. Una lista vacía deja el día sin comidas (descanso).")
public record DiaPlanRequest(
		@Schema(description = "No se puede repetir dentro del plan") @NotNull(message = "Indicá el día de la semana.")
		DiaSemana diaSemana,
		@NotNull(message = "Indicá las comidas del día (puede ser una lista vacía).")
		@Size(max = LimitesPlanAlimentacion.COMIDAS_POR_DIA_MAX,
				message = "Cada día puede tener hasta {max} comidas.")
		List<@NotNull(message = "Hay una comida vacía en la lista.") @Valid ComidaPlanificadaRequest> comidas) {
}
