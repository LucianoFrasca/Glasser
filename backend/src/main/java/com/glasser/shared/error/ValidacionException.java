package com.glasser.shared.error;

/**
 * Regla de negocio de validación que no se puede expresar con anotaciones sobre un campo (cantidades
 * entre elementos, referencias a datos que no existen). Responde 400 con código {@code VALIDACION}.
 * El mensaje se muestra al usuario, así que nunca debe incluir datos internos.
 */
public class ValidacionException extends RuntimeException {

	public ValidacionException(String mensaje) {
		super(mensaje);
	}
}
