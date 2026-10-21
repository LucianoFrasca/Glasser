package com.glasser.domain.alumno.dto;

import java.time.Instant;
import java.util.UUID;

import com.glasser.domain.alumno.entity.EstadoAlumno;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Datos del alumno, sin contraseña")
public record AlumnoResponse(
		UUID id,
		String nombre,
		String email,
		EstadoAlumno estado,
		@Schema(description = "Restricciones de salud; null si no tiene o el coach no las cargó") String restriccionesSalud,
		@Schema(description = "Momento en que aceptó el consentimiento; null si todavía no lo aceptó") Instant consentimientoEn,
		Instant creadoEn) {
}
