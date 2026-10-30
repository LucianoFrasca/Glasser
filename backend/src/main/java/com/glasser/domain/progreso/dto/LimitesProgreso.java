package com.glasser.domain.progreso.dto;

import java.time.Duration;
import java.time.LocalDate;

/**
 * Límites del progreso (RF-05). Los usan las anotaciones de los requests (primera barrera), el service
 * (reglas de negocio) y el procesamiento de la imagen; las cotas del peso y de la foto están además como
 * CHECK en la base.
 */
public final class LimitesProgreso {

	public static final String KG_MIN = "20";
	public static final String KG_MAX = "500";
	/** El peso se guarda con a lo sumo 1 decimal ({@code NUMERIC(4,1)}). */
	public static final int KG_DECIMALES_MAX = 1;

	/** Un peso nuevo o reemplazado puede ser de hoy o de hasta 7 días atrás (se sincroniza sin conexión). */
	public static final int PESO_DIAS_HACIA_ATRAS_MAX = 7;
	/** Ventana del listado de pesos cuando no se pide un rango. */
	public static final Duration PESO_VENTANA_POR_DEFECTO = Duration.ofDays(90);
	/** Máximo de días entre {@code desde} y {@code hasta} de un listado: acota las filas de la respuesta. */
	public static final int PESO_RANGO_MAX_DIAS = 366;

	/** Tope de la foto, tanto la que sube el cliente como el JPEG ya re-codificado. */
	public static final int FOTO_BYTES_MAX = 5 * 1024 * 1024;
	public static final int FOTO_LADO_MAX_PX = 4000;
	/** Memoria máxima de la imagen decodificada (4 bytes por píxel, unos 12 megapíxeles); se mide antes de decodificar. */
	public static final long FOTO_MEMORIA_DECODIFICADA_MAX = 48L * 1024 * 1024;
	/** Cuántas fotos se normalizan a la vez y cuánto espera una a que se libere un lugar. */
	public static final int FOTOS_PROCESANDO_MAX = 2;
	public static final Duration FOTO_ESPERA_CUPO = Duration.ofSeconds(2);
	public static final int FOTOS_POR_ALUMNO_MAX = 100;

	/** Piso de las fechas, igual que en entrenamiento (D-44) y registro de comidas (D-101). */
	public static final LocalDate FECHA_MINIMA = LocalDate.of(2020, 1, 1);

	private LimitesProgreso() {
	}
}
