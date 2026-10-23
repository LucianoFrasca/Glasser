package com.glasser.domain.nutricion.dto;

/**
 * Límites de un alimento. Los usan las anotaciones del request (primera barrera, con detalle por
 * campo) y el service; las mismas cotas están como CHECK en la base (V7).
 */
public final class LimitesAlimento {

	public static final int NOMBRE_MAX = 150;
	public static final int MARCA_MAX = 100;
	public static final int DESCRIPCION_PORCION_MAX = 100;
	public static final int BUSQUEDA_MAX = 100;
	/** Solo dígitos, de 8 a 14 (EAN-8, UPC-A, EAN-13, GTIN-14). */
	public static final String CODIGO_BARRAS_REGEX = "[0-9]{8,14}";
	/** Gramos, kcal y macros llegan hasta 10.000 (cota de los CHECK de {@code porcion_alimento}). */
	public static final String VALOR_MAX = "10000";

	/** Textos sin caracteres de control ni de formato como el que invierte el texto (PostgreSQL rechaza el NUL y el resto no tiene sentido en un nombre). */
	public static final String SIN_CARACTERES_DE_CONTROL = "[^\\p{Cntrl}\\p{Cf}]*";

	private LimitesAlimento() {
	}
}
