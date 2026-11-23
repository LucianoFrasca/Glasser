package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/** Todos los datos del alumno (RNF-29). Las fotos van solo como nombres de archivo, sin contenido. */
@Schema(description = "Todos los datos del alumno autenticado")
public record ExportacionAlumnoResponse(
		Instant generadoEn,
		AlumnoExportado alumno,
		@Schema(description = "null si el coach no cargó restricciones") RestriccionSaludExportada restriccionSalud,
		@Schema(description = "null si todavía no tiene rutina") RutinaExportada rutina,
		@Schema(description = "null si todavía no tiene plan") PlanExportado planAlimentacion,
		List<EntrenamientoExportado> entrenamientos,
		List<RegistroComidaExportado> registrosComida,
		List<PesoExportado> pesos,
		@Schema(description = "Nombres de archivo de las fotos de progreso, sin su contenido") List<UUID> fotosProgreso,
		List<EventoActividadExportado> eventosActividad,
		List<AlertaExportada> alertas,
		List<ResumenSemanalExportado> resumenesSemanales) {
}
