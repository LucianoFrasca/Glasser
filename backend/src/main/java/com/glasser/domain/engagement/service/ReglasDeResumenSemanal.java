package com.glasser.domain.engagement.service;

import java.time.LocalDate;

/**
 * Qué semanas tienen resumen. Son funciones puras de los días ya expresados en la zona del alumno. Una semana está
 * cerrada si su lunes es anterior al lunes de la semana en curso.
 */
final class ReglasDeResumenSemanal {

	/** Cuántas semanas hacia atrás se puede pedir un resumen, contadas desde el lunes de la semana en curso. */
	static final int SEMANAS_HACIA_ATRAS = 12;

	/**
	 * Días desde el lunes de la semana a partir de los cuales se guarda la foto: los 7 de la semana más 2 de margen para
	 * que sincronice lo que el alumno registró sin conexión (D-163). Con 9 es el miércoles siguiente al cierre.
	 */
	static final int DIAS_HASTA_CONGELAR = 9;

	private ReglasDeResumenSemanal() {
	}

	/** El lunes de la última semana cerrada, la que se devuelve cuando el cliente no pide una. */
	static LocalDate ultimaSemanaCerrada(LocalDate hoy) {
		return ReglasDeAlertas.lunesDe(hoy).minusWeeks(1);
	}

	/** @return true si ya pasaron 2 días completos desde el cierre de la semana y la foto se puede guardar */
	static boolean sePuedeGuardar(LocalDate lunes, LocalDate hoy) {
		return !hoy.isBefore(lunes.plusDays(DIAS_HASTA_CONGELAR));
	}

	/**
	 * @param lunes semana pedida, ya validada como lunes
	 * @param diaDelConsentimiento día en que el alumno aceptó el consentimiento, en su zona
	 * @return true si la semana está cerrada, no tiene más de {@value #SEMANAS_HACIA_ATRAS} semanas y no es anterior a
	 *         la semana del consentimiento (antes no hay datos de salud que resumir)
	 */
	static boolean hayResumen(LocalDate lunes, LocalDate hoy, LocalDate diaDelConsentimiento) {
		LocalDate lunesActual = ReglasDeAlertas.lunesDe(hoy);
		return lunes.isBefore(lunesActual)
				&& !lunes.isBefore(lunesActual.minusWeeks(SEMANAS_HACIA_ATRAS))
				&& !lunes.isBefore(ReglasDeAlertas.lunesDe(diaDelConsentimiento));
	}
}
