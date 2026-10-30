package com.glasser.shared.error;

/** El alumno ya tiene el máximo de fotos de progreso. Responde 409. */
public class LimiteDeFotosException extends RuntimeException {

	public static final String MENSAJE = "Llegaste al máximo de fotos de progreso. Borrá alguna para subir otra.";

	public LimiteDeFotosException() {
		super(MENSAJE);
	}
}
