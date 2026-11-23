package com.glasser.domain.cuenta.dto;

import java.time.Instant;

import com.glasser.domain.alumno.entity.EstadoAlumno;
import io.swagger.v3.oas.annotations.media.Schema;

/** Datos de la cuenta del alumno. Nunca incluye la contraseña, su hash ni los refresh tokens. */
public record AlumnoExportado(
		String nombre,
		String email,
		EstadoAlumno estado,
		String zonaHoraria,
		@Schema(description = "Cuándo aceptó el consentimiento; null si nunca lo aceptó") Instant consentimientoEn,
		Instant creadoEn) {
}
