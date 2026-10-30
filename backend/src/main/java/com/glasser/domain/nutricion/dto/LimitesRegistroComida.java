package com.glasser.domain.nutricion.dto;

import java.time.LocalDate;

/**
 * Límites del registro de comidas (RF-03). Los usan las anotaciones del request (primera barrera, con detalle
 * por campo) y el service (reglas de negocio); las mismas cotas de datos están como CHECK en la base (V9).
 */
public final class LimitesRegistroComida {

	public static final int DESCRIPCION_MAX = 300;
	public static final String SIN_CARACTERES_DE_CONTROL = "[^\\p{Cntrl}\\p{Cf}]*";

	/** Los alimentos de un registro EDITADO o REEMPLAZADO caben en los límites de una comida del plan. */
	public static final int ALIMENTOS_MAX = LimitesPlanAlimentacion.ALIMENTOS_POR_COMIDA_MAX;

	/**
	 * Tope de registros de un alumno en una misma fecha. Una fecha admite como mucho las 8 comidas de un día de
	 * una versión del plan, pero tras editar el plan varias versiones comparten el día de la semana: el doble
	 * cubre cualquier uso real y acota cuántas filas puede crear una cuenta mientras no haya rate limiting (D-20).
	 */
	public static final int REGISTROS_POR_FECHA_MAX = 2 * LimitesPlanAlimentacion.COMIDAS_POR_DIA_MAX;

	/**
	 * La fecha es la del dispositivo y puede ir un día adelante de la del servidor (UTC) según la zona horaria;
	 * más allá es futuro.
	 */
	public static final int DIAS_DE_FUTURO_MAX = 1;

	/**
	 * Cuánto hacia atrás puede registrarse una comida: un registro hecho sin conexión se sincroniza días después,
	 * pero no meses. Acota las fechas distintas por cuenta (con el tope por fecha, las filas totales) mientras no
	 * haya rate limiting (D-20); coincide con la antigüedad que guarda la caché del dispositivo.
	 */
	public static final int DIAS_DE_PASADO_MAX = 90;

	/** Piso fijo de las consultas y del CHECK de la base: una fecha absurda se rechaza. */
	public static final LocalDate FECHA_MINIMA = LocalDate.of(2020, 1, 1);

	private LimitesRegistroComida() {
	}
}
