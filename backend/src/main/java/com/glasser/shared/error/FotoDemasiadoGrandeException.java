package com.glasser.shared.error;

/** La foto pasa el tope de 5 MB. Responde 413. */
public class FotoDemasiadoGrandeException extends RuntimeException {

	public static final String MENSAJE = "La foto pesa más de 5 MB.";

	public FotoDemasiadoGrandeException() {
		super(MENSAJE);
	}
}
