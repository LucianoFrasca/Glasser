package com.glasser.domain.alumno.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

/** Confirmación explícita del consentimiento, para no aceptarlo con un POST vacío. */
@Schema(description = "Aceptación explícita del consentimiento de datos de salud")
public record ConsentimientoRequest(
		@Schema(example = "true") @AssertTrue(message = "tenés que aceptar para continuar") boolean acepto) {
}
