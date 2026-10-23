package com.glasser.domain.nutricion.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Porción con sus macros. Los macros son los de esa porción entera, no por 100 g")
public record PorcionRequest(
		@Schema(example = "1 feta (30 g)")
		@NotBlank(message = "Escribí qué porción es, por ejemplo \"100 g\".")
		@Size(max = LimitesAlimento.DESCRIPCION_PORCION_MAX, message = "La descripción de la porción admite hasta 100 caracteres.")
		@Pattern(regexp = LimitesAlimento.SIN_CARACTERES_DE_CONTROL, message = "La descripción de la porción tiene caracteres no permitidos.")
		String descripcion,
		@Schema(example = "30", description = "Peso de la porción en gramos, mayor a 0 y hasta 10000")
		@NotNull(message = "Indicá cuántos gramos tiene la porción.")
		@DecimalMin(value = "0", inclusive = false, message = "Los gramos tienen que ser mayores a 0.")
		@DecimalMax(value = LimitesAlimento.VALOR_MAX, message = "Los gramos no pueden pasar de 10000.")
		@Digits(integer = 5, fraction = 2, message = "Los gramos admiten hasta 2 decimales.")
		BigDecimal gramos,
		@Schema(example = "120.5")
		@NotNull(message = "Indicá las kcal.")
		@DecimalMin(value = "0", message = "Las kcal no pueden ser negativas.")
		@DecimalMax(value = LimitesAlimento.VALOR_MAX, message = "Las kcal no pueden pasar de 10000.")
		@Digits(integer = 5, fraction = 2, message = "Las kcal admiten hasta 2 decimales.")
		BigDecimal kcal,
		@Schema(example = "8.2", description = "Gramos de proteínas de la porción")
		@NotNull(message = "Indicá las proteínas.")
		@DecimalMin(value = "0", message = "Las proteínas no pueden ser negativas.")
		@DecimalMax(value = LimitesAlimento.VALOR_MAX, message = "Las proteínas no pueden pasar de 10000.")
		@Digits(integer = 5, fraction = 2, message = "Las proteínas admiten hasta 2 decimales.")
		BigDecimal proteinas,
		@Schema(example = "1.5", description = "Gramos de carbohidratos de la porción")
		@NotNull(message = "Indicá los carbohidratos.")
		@DecimalMin(value = "0", message = "Los carbohidratos no pueden ser negativos.")
		@DecimalMax(value = LimitesAlimento.VALOR_MAX, message = "Los carbohidratos no pueden pasar de 10000.")
		@Digits(integer = 5, fraction = 2, message = "Los carbohidratos admiten hasta 2 decimales.")
		BigDecimal carbohidratos,
		@Schema(example = "9", description = "Gramos de grasas de la porción")
		@NotNull(message = "Indicá las grasas.")
		@DecimalMin(value = "0", message = "Las grasas no pueden ser negativas.")
		@DecimalMax(value = LimitesAlimento.VALOR_MAX, message = "Las grasas no pueden pasar de 10000.")
		@Digits(integer = 5, fraction = 2, message = "Las grasas admiten hasta 2 decimales.")
		BigDecimal grasas) {
}
