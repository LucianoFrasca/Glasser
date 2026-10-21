package com.glasser.domain.rutina.dto;

/**
 * Límites de la rutina (RF-02). Los usan las anotaciones de los requests (primera barrera, con
 * detalle por campo) y el service (reglas de negocio); las mismas cotas están como CHECK en la base.
 */
public final class LimitesRutina {

	public static final int DIAS_MIN = 1;
	public static final int DIAS_MAX = 7;
	public static final int EJERCICIOS_POR_DIA_MIN = 1;
	public static final int EJERCICIOS_POR_DIA_MAX = 20;
	public static final int NOMBRE_DIA_MAX = 60;

	public static final int SERIES_MIN = 1;
	public static final int SERIES_MAX = 10;
	public static final int REPETICIONES_MIN = 1;
	public static final int REPETICIONES_MAX = 100;
	public static final int DESCANSO_SEGUNDOS_MIN = 0;
	public static final int DESCANSO_SEGUNDOS_MAX = 600;
	/** Cota de {@code NUMERIC(5,2)}: hasta 999,99 kg. */
	public static final String CARGA_KG_MAX = "999.99";
	public static final int NOTA_MAX = 200;

	/**
	 * Textos sin caracteres de control (PostgreSQL rechaza el NUL y el resto no tiene sentido en un nombre).
	 * La nota admite saltos de línea.
	 */
	public static final String SIN_CARACTERES_DE_CONTROL = "[^\\p{Cntrl}]*";
	public static final String SIN_CARACTERES_DE_CONTROL_SALVO_SALTOS = "(?:[^\\p{Cntrl}]|[\\r\\n])*";

	private LimitesRutina() {
	}
}
