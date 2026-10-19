package com.glasser.shared.error;

/**
 * Login fallido. Email inexistente y contraseña errónea lanzan esta misma excepción, con el mismo
 * mensaje, para no revelar qué cuentas existen.
 */
public class CredencialesInvalidasException extends RuntimeException {

	public static final String MENSAJE = "El email o la contraseña no son correctos.";

	public CredencialesInvalidasException() {
		super(MENSAJE);
	}
}
