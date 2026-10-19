package com.glasser.shared.error;

/**
 * El refresh token no sirve: no existe, venció, ya se usó o está revocado. Todos los casos dan el
 * mismo mensaje para no revelar el motivo.
 */
public class SesionInvalidaException extends RuntimeException {

	public static final String MENSAJE = "Tu sesión terminó. Iniciá sesión de nuevo.";

	public SesionInvalidaException() {
		super(MENSAJE);
	}
}
