package com.glasser.shared.error;

/**
 * Se lanza cuando un recurso no existe o pertenece a otro usuario. Los dos casos son
 * indistinguibles a propósito: así la API no revela qué ids existen.
 */
public class RecursoNoEncontradoException extends RuntimeException {

	public static final String MENSAJE = "No encontramos lo que buscás.";

	public RecursoNoEncontradoException() {
		super(MENSAJE);
	}
}
