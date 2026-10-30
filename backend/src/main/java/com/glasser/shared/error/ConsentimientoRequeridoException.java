package com.glasser.shared.error;

/** El alumno todavía no aceptó el consentimiento de datos de salud (RNF-27). Responde 409. */
public class ConsentimientoRequeridoException extends RuntimeException {

	public static final String MENSAJE = "Para guardar tu peso y tus fotos, primero aceptá el consentimiento.";

	public ConsentimientoRequeridoException() {
		super(MENSAJE);
	}
}
