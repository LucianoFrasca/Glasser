package com.glasser.domain.nutricion.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.ModalidadRegistroComida;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Registro de una comida del plan. \"Comí lo asignado\" es el mínimo: id, comidaPlanificadaId, "
		+ "fecha y modalidad PLAN_COMPLETO. Los macros no se mandan: el servidor los calcula.")
public record RegistrarComidaRequest(
		@Schema(description = "UUID v4 generado en el dispositivo. Si ya existe para este alumno, la respuesta es el "
				+ "registro existente (200) y no se crea otro")
		@NotNull(message = "Falta el identificador del registro.")
		UUID id,
		@Schema(description = "Comida del plan del alumno (de la versión vigente o de una ya cerrada)")
		@NotNull(message = "Elegí la comida que registrás.")
		UUID comidaPlanificadaId,
		@Schema(description = "Día en que comió, en la fecha del dispositivo. Tiene que ser el día de la semana de la "
				+ "comida planificada; no puede ser futura ni anterior a 2020", example = "2026-10-26")
		@NotNull(message = "Indicá qué día comiste.")
		LocalDate fecha,
		@Schema(description = "PLAN_COMPLETO: comió lo asignado (sin alimentos ni descripción). EDITADO: los mismos "
				+ "alimentos del plan con alguna cantidad o porción distinta (alimentos obligatorios). REEMPLAZADO: al "
				+ "menos un alimento que no está en la comida (alimentos obligatorios). LIBRE: otra cosa, con "
				+ "descripción y sin macros")
		@NotNull(message = "Indicá cómo comiste.")
		ModalidadRegistroComida modalidad,
		@Schema(nullable = true, description = "Alimentos consumidos; solo en EDITADO y REEMPLAZADO (de 1 a 20, sin "
				+ "repetir alimento)")
		@Size(max = LimitesRegistroComida.ALIMENTOS_MAX, message = "No puede haber más de {max} alimentos.")
		@Valid
		List<AlimentoConsumidoRequest> alimentos,
		@Schema(nullable = true, description = "Qué comió; obligatoria y solo válida en LIBRE (hasta 300 caracteres)")
		@Size(max = LimitesRegistroComida.DESCRIPCION_MAX, message = "La descripción no puede pasar de {max} caracteres.")
		@Pattern(regexp = LimitesRegistroComida.SIN_CARACTERES_DE_CONTROL, message = "La descripción tiene caracteres no permitidos.")
		String descripcion) {
}
