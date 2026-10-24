package com.glasser.domain.nutricion.entity;

/** De dónde viene un alimento. Los valores coinciden con la tabla {@code fuente_alimento}. */
public enum FuenteAlimento {
	/** Cargado por el equipo desde la planilla curada. Global. */
	CURADURIA,
	/** Traído de Open Food Facts al escanear un código de barras. Global. */
	OPEN_FOOD_FACTS,
	/** Cargado a mano por un usuario. Privado de quien lo creó. */
	MANUAL
}
