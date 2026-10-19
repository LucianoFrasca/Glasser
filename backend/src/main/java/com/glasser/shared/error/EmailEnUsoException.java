package com.glasser.shared.error;

/** Ya existe una cuenta con ese email (sin distinguir mayúsculas). */
public class EmailEnUsoException extends RuntimeException {

	public static final String MENSAJE = "No pudimos crear la cuenta con ese email. Probá con otro o iniciá sesión.";

	public EmailEnUsoException() {
		super(MENSAJE);
	}
}
