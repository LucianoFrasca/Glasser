package com.glasser.domain.nutricion.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.ModalidadRegistroComida;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Comida registrada por el alumno, con lo asignado y lo consumido")
public record RegistroComidaResponse(
		UUID id,
		UUID comidaPlanificadaId,
		@Schema(example = "Desayuno") String nombreComida,
		LocalDate fecha,
		ModalidadRegistroComida modalidad,
		@Schema(nullable = true, description = "Qué comió; solo en LIBRE") String descripcion,
		@Schema(description = "Alimentos consumidos. En PLAN_COMPLETO son los asignados; en LIBRE, ninguno")
		List<AlimentoConsumidoResponse> alimentos,
		@Schema(description = "Lo que el plan asignaba a esta comida") MacrosResponse asignado,
		@Schema(nullable = true, description = "Lo que comió, calculado con las porciones. null en LIBRE: no suma "
				+ "macros (no es 0)") MacrosResponse consumido,
		@Schema(description = "Momento en que el servidor recibió el registro") Instant registradoEn) {
}
