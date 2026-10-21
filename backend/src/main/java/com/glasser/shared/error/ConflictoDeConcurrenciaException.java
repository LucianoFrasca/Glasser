package com.glasser.shared.error;

/** Dos escrituras sobre el mismo recurso chocaron contra una restricción única de la base. Responde 409. */
public class ConflictoDeConcurrenciaException extends RuntimeException {

	public static final String MENSAJE = "Otro guardado se procesó al mismo tiempo. Volvé a cargar e intentá de nuevo.";

	public ConflictoDeConcurrenciaException() {
		super(MENSAJE);
	}
}
