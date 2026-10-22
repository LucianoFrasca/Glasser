package com.glasser.domain.entrenamiento.dto;

import java.time.Duration;
import java.time.Instant;

/**
 * Límites del entrenamiento (RF-01). Los usan las anotaciones de los requests (primera barrera, con
 * detalle por campo) y el service (reglas de negocio); las mismas cotas están como CHECK en la base.
 */
public final class LimitesEntrenamiento {

	/** Cota de {@code NUMERIC(6,2)} con el CHECK: hasta 999,99 kg. El 0 vale (peso corporal). */
	public static final String PESO_KG_MAX = "999.99";
	public static final int REPETICIONES_MIN = 1;
	public static final int REPETICIONES_MAX = 100;
	public static final int RIR_MIN = 0;
	public static final int RIR_MAX = 5;
	/** El tope de {@code orden} es también el tope de series de una sesión: el orden es único por sesión. */
	public static final int ORDEN_MIN = 1;
	public static final int ORDEN_MAX = 200;

	/**
	 * Cuánto puede adelantarse la fecha que manda el cliente respecto del reloj del servidor. Cubre
	 * relojes del teléfono apenas desfasados.
	 */
	public static final Duration TOLERANCIA_FUTURO = Duration.ofMinutes(5);

	/**
	 * Fecha más vieja que se acepta del cliente. Es un piso fijo y lejano: una sesión hecha sin conexión se
	 * sincroniza días después, pero una fecha absurda (por ejemplo, antes del rango de {@code timestamptz})
	 * se rechaza con 400 en vez de llegar a la base.
	 */
	public static final Instant FECHA_MINIMA = Instant.parse("2020-01-01T00:00:00Z");

	/**
	 * Tope de sesiones que empiezan a menos de {@link #VENTANA_DEL_TOPE} de una nueva. Ningún alumno real
	 * llega (ni sincronizando semanas sin conexión, porque cuenta por la fecha de inicio y no por la de
	 * llegada); acota cuántas filas puede crear una cuenta mientras no haya rate limiting (D-20).
	 */
	public static final int SESIONES_EN_LA_VENTANA_MAX = 20;
	public static final Duration VENTANA_DEL_TOPE = Duration.ofHours(24);

	/** El historial devuelve las sesiones de los últimos 90 días (los que el alumno conserva sin conexión). */
	public static final Duration VENTANA_DEL_HISTORIAL = Duration.ofDays(90);

	private LimitesEntrenamiento() {
	}
}
