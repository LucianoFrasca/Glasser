package com.glasser.domain.nutricion.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Alimento que carga el usuario a mano. Queda privado: solo lo ve quien lo creó")
public record CrearAlimentoRequest(
		@Schema(example = "Queso cremoso")
		@NotBlank(message = "Escribí el nombre del alimento.")
		@Size(max = LimitesAlimento.NOMBRE_MAX, message = "El nombre admite hasta 150 caracteres.")
		@Pattern(regexp = LimitesAlimento.SIN_CARACTERES_DE_CONTROL, message = "El nombre tiene caracteres no permitidos.")
		String nombre,
		@Schema(nullable = true, example = "La Serenísima")
		@Size(max = LimitesAlimento.MARCA_MAX, message = "La marca admite hasta 100 caracteres.")
		@Pattern(regexp = LimitesAlimento.SIN_CARACTERES_DE_CONTROL, message = "La marca tiene caracteres no permitidos.")
		String marca,
		@Schema(nullable = true, example = "7790742001234",
				description = "Solo dígitos, de 8 a 14. Opcional. No se puede repetir entre tus alimentos")
		@Pattern(regexp = LimitesAlimento.CODIGO_BARRAS_REGEX, message = "El código de barras tiene que tener entre 8 y 14 dígitos.")
		String codigoBarras,
		@Valid
		@NotNull(message = "Indicá la porción y sus macros.")
		PorcionRequest porcion) {
}
