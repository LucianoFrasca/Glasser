package com.glasser.shared.error;

/** Ya hay otra serie con ese orden en el mismo entrenamiento. Responde 409. */
public class OrdenDeSerieRepetidoException extends RuntimeException {

	public static final String MENSAJE = "Ya hay otra serie con ese orden en este entrenamiento.";

	public OrdenDeSerieRepetidoException() {
		super(MENSAJE);
	}
}
