package com.glasser.shared.error;

/** La comida ya tiene un registro del alumno para esa fecha, con otro id. Responde 409. */
public class ComidaYaRegistradaException extends RuntimeException {

	public static final String MENSAJE = "Esa comida ya está registrada para ese día.";

	public ComidaYaRegistradaException() {
		super(MENSAJE);
	}
}
