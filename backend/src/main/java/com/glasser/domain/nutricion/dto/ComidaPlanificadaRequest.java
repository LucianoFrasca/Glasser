package com.glasser.domain.nutricion.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Una comida del día con sus alimentos. El orden de la lista es el orden de los alimentos.")
public record ComidaPlanificadaRequest(
		@Schema(example = "Desayuno", description = "Único dentro del día, sin distinguir mayúsculas ni espacios sobrantes")
		@NotBlank(message = "Poné un nombre a la comida.")
		@Size(max = LimitesPlanAlimentacion.NOMBRE_COMIDA_MAX, message = "El nombre de la comida no puede pasar de {max} caracteres.")
		@Pattern(regexp = LimitesAlimento.SIN_CARACTERES_DE_CONTROL, message = "El nombre de la comida tiene caracteres no permitidos.")
		String nombre,
		@NotNull(message = "Cada comida necesita al menos un alimento.")
		@Size(min = LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MIN, max = LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MAX,
				message = "Cada comida tiene que tener entre {min} y {max} alimentos.")
		List<@NotNull(message = "Hay un alimento vacío en la lista.") @Valid AlimentoPlanificadoRequest> alimentos) {
}
