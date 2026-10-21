package com.glasser.shared.error;

/**
 * Se intentó una transición de estado que no es válida desde el estado actual del recurso (por
 * ejemplo, reactivar un alumno que no está pausado). El mensaje nombra la transición y el estado
 * de origen; no filtra nada más.
 */
public class TransicionDeEstadoInvalidaException extends RuntimeException {

	public TransicionDeEstadoInvalidaException(String transicion, String estadoActual) {
		super("No se puede " + transicion + " estando en estado " + estadoActual + ".");
	}
}
