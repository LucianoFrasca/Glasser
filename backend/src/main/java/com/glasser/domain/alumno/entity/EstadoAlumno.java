package com.glasser.domain.alumno.entity;

/** Estado del alumno. Se guarda como texto y la base lo restringe con un CHECK. */
public enum EstadoAlumno {
	INVITADO,
	ACTIVO,
	PAUSADO,
	BAJA
}
