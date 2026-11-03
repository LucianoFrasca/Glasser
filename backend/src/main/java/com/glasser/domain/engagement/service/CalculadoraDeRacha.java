package com.glasser.domain.engagement.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Racha de días con actividad. Es una función pura de los días con actividad y del día de hoy (ya expresados en la
 * zona del alumno). Un día sin actividad entre dos días con actividad no corta la racha (día de gracia); dos
 * seguidos, sí. Cuenta días con actividad: el día de gracia no suma.
 */
final class CalculadoraDeRacha {

	/** Distancia máxima entre dos días con actividad para seguir en la misma racha: un día de gracia en el medio. */
	private static final long SALTO_MAXIMO_DIAS = 2;

	record Racha(int actual, int maxima, LocalDate ultimaActividad, boolean enRiesgoHoy) {
	}

	private CalculadoraDeRacha() {
	}

	/**
	 * @param diasConActividad días distintos, del más viejo al más nuevo y sin días posteriores a {@code hoy}
	 */
	static Racha calcular(List<LocalDate> diasConActividad, LocalDate hoy) {
		int corrida = 0;
		int maxima = 0;
		LocalDate anterior = null;
		for (LocalDate dia : diasConActividad) {
			corrida = anterior != null && ChronoUnit.DAYS.between(anterior, dia) <= SALTO_MAXIMO_DIAS ? corrida + 1 : 1;
			maxima = Math.max(maxima, corrida);
			anterior = dia;
		}
		// La corrida que termina en el último día sigue viva mientras no pasen más de dos días desde entonces.
		boolean viva = anterior != null && ChronoUnit.DAYS.between(anterior, hoy) <= SALTO_MAXIMO_DIAS;
		int actual = viva ? corrida : 0;
		return new Racha(actual, maxima, anterior, viva && !anterior.equals(hoy));
	}
}
