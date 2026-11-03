package com.glasser.domain.engagement.service;

/**
 * Adherencia alimentaria (D-159): comidas registradas sobre las que el plan asigna, con tope 1 y dos decimales. Es un
 * conteo de comidas, no de macros. La comparten el tablero y el resumen semanal.
 */
final class Adherencia {

	private Adherencia() {
	}

	/** @return la proporción entre 0 y 1, o null si el plan no asigna comidas en el tramo */
	static Double calcular(long registradas, long asignadas) {
		if (asignadas == 0) {
			return null;
		}
		return Math.round(Math.min(1.0, (double) registradas / asignadas) * 100) / 100.0;
	}
}
