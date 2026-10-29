package com.glasser.shared.error;

/** El alumno ya tiene el máximo de comidas registradas en esa fecha. Responde 409. */
public class LimiteDeRegistrosDeComidaException extends RuntimeException {

	public static final String MENSAJE = "Ya registraste el máximo de comidas para ese día.";

	public LimiteDeRegistrosDeComidaException() {
		super(MENSAJE);
	}
}
