package com.glasser.shared.error;

/** El alumno ya tiene el máximo de sesiones que empiezan cerca de la nueva. Responde 409. */
public class LimiteDeEntrenamientosException extends RuntimeException {

	public static final String MENSAJE = "Ya registraste el máximo de entrenamientos para ese día.";

	public LimiteDeEntrenamientosException() {
		super(MENSAJE);
	}
}
