package com.glasser.domain.nutricion.entity;

/** Cómo comió el alumno una comida planificada (RF-03). */
public enum ModalidadRegistroComida {
	/** Comió exactamente lo asignado. */
	PLAN_COMPLETO,
	/** Los mismos alimentos del plan, con cantidades o porciones distintas. */
	EDITADO,
	/** Al menos un alimento distinto de los del plan. */
	REEMPLAZADO,
	/** Comió otra cosa, descripta con texto: cuenta como registrada pero no suma macros. */
	LIBRE
}
