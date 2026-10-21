package com.glasser.domain.alumno.dto;

import java.util.UUID;

import com.glasser.domain.alumno.entity.EstadoAlumno;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Datos del alumno recién creado, con su contraseña provisoria")
public record AltaAlumnoResponse(
		UUID id,
		String nombre,
		String email,
		EstadoAlumno estado,
		@Schema(description = "Contraseña provisoria en claro. Se muestra una única vez acá, nunca se vuelve a "
				+ "poder recuperar ni se loguea en ningún lado.") String passwordProvisoria) {
}
