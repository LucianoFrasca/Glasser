package com.glasser.domain.nutricion.dto;

/**
 * Límites del plan de alimentación (RF-03). Los usan las anotaciones de los requests (primera barrera, con
 * detalle por campo) y el service (reglas de negocio); las mismas cotas están como CHECK en la base (V8).
 */
public final class LimitesPlanAlimentacion {

	public static final int DIAS_MIN = 1;
	/** Los siete días de la semana, sin repetir. */
	public static final int DIAS_MAX = 7;
	public static final int COMIDAS_POR_DIA_MAX = 8;
	public static final int NOMBRE_COMIDA_MAX = 60;
	public static final int ALIMENTOS_POR_COMIDA_MIN = 1;
	public static final int ALIMENTOS_POR_COMIDA_MAX = 20;
	/** Cota de {@code NUMERIC(6,2)}: hasta 9999,99 porciones, con 2 decimales. */
	public static final String CANTIDAD_MAX = "9999.99";
	public static final int CANTIDAD_ENTEROS = 4;
	public static final int CANTIDAD_DECIMALES = 2;

	private LimitesPlanAlimentacion() {
	}
}
