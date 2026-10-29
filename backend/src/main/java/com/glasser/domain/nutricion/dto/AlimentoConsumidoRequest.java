package com.glasser.domain.nutricion.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Un alimento que el alumno comió, en una cantidad de porciones")
public record AlimentoConsumidoRequest(
		@Schema(description = "Alimento global (curaduría u Open Food Facts) o un alimento manual propio del alumno")
		@NotNull(message = "Elegí un alimento.")
		UUID alimentoId,
		@Schema(description = "Porción del alimento elegido")
		@NotNull(message = "Elegí una porción.")
		UUID porcionId,
		@Schema(example = "1.5", description = "Cantidad de porciones: mayor a 0, hasta 9999,99 y con 2 decimales como máximo")
		@NotNull(message = "Indicá la cantidad.")
		@DecimalMin(value = "0", inclusive = false, message = "La cantidad tiene que ser mayor a 0.")
		@DecimalMax(value = LimitesPlanAlimentacion.CANTIDAD_MAX, message = "La cantidad no puede pasar de {value}.")
		@Digits(integer = LimitesPlanAlimentacion.CANTIDAD_ENTEROS, fraction = LimitesPlanAlimentacion.CANTIDAD_DECIMALES,
				message = "La cantidad admite hasta 2 decimales.")
		BigDecimal cantidad) {
}
