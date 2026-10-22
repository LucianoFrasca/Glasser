package com.glasser.domain.entrenamiento.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Una serie registrada dentro de un entrenamiento")
public record RegistrarSerieRequest(
		@Schema(description = "UUID generado en el dispositivo. Si ya existe en este entrenamiento, la respuesta "
				+ "es la serie existente (200) y no se crea otra")
		@NotNull(message = "Falta el identificador de la serie.")
		UUID id,
		@Schema(description = "Ejercicio del catálogo que se hizo realmente; puede ser distinto del planificado")
		@NotNull(message = "Elegí el ejercicio que hiciste.")
		UUID ejercicioId,
		@Schema(nullable = true, description = "Ejercicio planificado (de la rutina) al que corresponde o que "
				+ "reemplaza. Tiene que ser del mismo día del entrenamiento. null si es un ejercicio extra")
		UUID ejercicioRutinaId,
		@Schema(example = "1", description = "Posición de la serie dentro de la sesión, de 1 a 200; no se repite "
				+ "dentro de un entrenamiento")
		@NotNull(message = "Indicá el orden de la serie.")
		@Min(value = LimitesEntrenamiento.ORDEN_MIN, message = "El orden de la serie tiene que ser entre 1 y 200.")
		@Max(value = LimitesEntrenamiento.ORDEN_MAX, message = "El orden de la serie tiene que ser entre 1 y 200.")
		Integer orden,
		@Schema(example = "80.5", description = "Peso en kg, de 0 a 999,99 con hasta 2 decimales. 0 es válido "
				+ "(peso corporal)")
		@NotNull(message = "Indicá el peso.")
		@DecimalMin(value = "0", message = "El peso no puede ser negativo.")
		@DecimalMax(value = LimitesEntrenamiento.PESO_KG_MAX, message = "El peso no puede pasar de 999,99 kg.")
		@Digits(integer = 3, fraction = 2, message = "El peso admite hasta 2 decimales.")
		BigDecimal pesoKg,
		@Schema(example = "10")
		@NotNull(message = "Indicá las repeticiones.")
		@Min(value = LimitesEntrenamiento.REPETICIONES_MIN, message = "Las repeticiones tienen que ser entre 1 y 100.")
		@Max(value = LimitesEntrenamiento.REPETICIONES_MAX, message = "Las repeticiones tienen que ser entre 1 y 100.")
		Integer repeticiones,
		@Schema(example = "2", nullable = true, description = "Repeticiones en reserva, de 0 a 5; null si no se "
				+ "registró (no es lo mismo que 0)")
		@Min(value = LimitesEntrenamiento.RIR_MIN, message = "El RIR tiene que ser entre 0 y 5.")
		@Max(value = LimitesEntrenamiento.RIR_MAX, message = "El RIR tiene que ser entre 0 y 5.")
		Integer rir,
		@Schema(description = "Momento en que se hizo la serie. No puede estar más de 5 minutos en el futuro")
		@NotNull(message = "Indicá cuándo hiciste la serie.")
		Instant realizadaEn) {
}
