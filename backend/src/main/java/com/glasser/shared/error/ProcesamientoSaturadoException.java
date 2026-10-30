package com.glasser.shared.error;

/** No hay cupo para procesar otra foto en este momento. Responde 503; el cliente reintenta con el mismo id. */
public class ProcesamientoSaturadoException extends RuntimeException {

	public static final String MENSAJE = "El servidor está procesando muchas fotos. Probá de nuevo en unos segundos.";

	public ProcesamientoSaturadoException() {
		super(MENSAJE);
	}
}
