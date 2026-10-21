package com.glasser.shared.error;

/** El alumno ya había aceptado el consentimiento antes. Es inmutable (RNF-27): no se puede reaceptar. */
public class ConsentimientoYaAceptadoException extends RuntimeException {

	public static final String MENSAJE = "Ya habías aceptado el consentimiento antes.";

	public ConsentimientoYaAceptadoException() {
		super(MENSAJE);
	}
}
