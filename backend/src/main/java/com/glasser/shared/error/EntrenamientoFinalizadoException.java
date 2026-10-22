package com.glasser.shared.error;

/** Se quiso registrar una serie nueva en un entrenamiento que ya está FINALIZADO. Responde 409. */
public class EntrenamientoFinalizadoException extends RuntimeException {

	public static final String MENSAJE = "Este entrenamiento ya está finalizado. Empezá uno nuevo para seguir registrando series.";

	public EntrenamientoFinalizadoException() {
		super(MENSAJE);
	}
}
