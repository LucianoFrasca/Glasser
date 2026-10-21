package com.glasser.domain.rutina.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Un ejercicio del catálogo dentro de un día, con sus parámetros")
public record EjercicioRutinaRequest(
		@Schema(description = "Id del ejercicio en el catálogo")
		@NotNull(message = "Elegí un ejercicio del catálogo.")
		UUID ejercicioId,
		@Schema(example = "4")
		@NotNull(message = "Indicá cuántas series.")
		@Min(value = LimitesRutina.SERIES_MIN, message = "Las series tienen que ser entre 1 y 10.")
		@Max(value = LimitesRutina.SERIES_MAX, message = "Las series tienen que ser entre 1 y 10.")
		Integer series,
		@Schema(example = "8", description = "Mínimo del rango de repeticiones. Un número fijo se carga con min = max")
		@NotNull(message = "Indicá las repeticiones mínimas.")
		@Min(value = LimitesRutina.REPETICIONES_MIN, message = "Las repeticiones mínimas tienen que ser entre 1 y 100.")
		@Max(value = LimitesRutina.REPETICIONES_MAX, message = "Las repeticiones mínimas tienen que ser entre 1 y 100.")
		Integer repeticionesMin,
		@Schema(example = "12", description = "Máximo del rango de repeticiones; no puede ser menor que el mínimo")
		@NotNull(message = "Indicá las repeticiones máximas.")
		@Min(value = LimitesRutina.REPETICIONES_MIN, message = "Las repeticiones máximas tienen que ser entre 1 y 100.")
		@Max(value = LimitesRutina.REPETICIONES_MAX, message = "Las repeticiones máximas tienen que ser entre 1 y 100.")
		Integer repeticionesMax,
		@Schema(example = "90")
		@NotNull(message = "Indicá el descanso entre series.")
		@Min(value = LimitesRutina.DESCANSO_SEGUNDOS_MIN, message = "El descanso tiene que ser entre 0 y 600 segundos.")
		@Max(value = LimitesRutina.DESCANSO_SEGUNDOS_MAX, message = "El descanso tiene que ser entre 0 y 600 segundos.")
		Integer descansoSegundos,
		@Schema(example = "60.5", nullable = true,
				description = "Carga sugerida en kg; null si no se sugiere carga (no es lo mismo que 0)")
		@DecimalMin(value = "0", message = "La carga sugerida no puede ser negativa.")
		@DecimalMax(value = LimitesRutina.CARGA_KG_MAX, message = "La carga sugerida no puede pasar de 999,99 kg.")
		@Digits(integer = 3, fraction = 2, message = "La carga sugerida admite hasta 2 decimales.")
		BigDecimal cargaSugeridaKg,
		@Schema(description = "Si el alumno tiene que registrar el RIR (repeticiones en reserva) en este ejercicio")
		@NotNull(message = "Indicá si el ejercicio pide RIR.")
		Boolean pideRir,
		@Schema(example = "Pausa de un segundo abajo", nullable = true,
				description = "Opcional; vacía se guarda como null. No es para datos de salud: esos van en las "
						+ "restricciones del alumno, que requieren su consentimiento")
		@Size(max = LimitesRutina.NOTA_MAX, message = "La nota no puede pasar de 200 caracteres.")
		@Pattern(regexp = LimitesRutina.SIN_CARACTERES_DE_CONTROL_SALVO_SALTOS,
				message = "La nota tiene caracteres no permitidos.")
		String nota) {
}
