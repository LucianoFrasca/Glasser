package com.glasser.android.feature.entrenamiento.domain

import java.time.Duration
import java.time.Instant

/** Centésimas de kg que entran en un kg: el peso de una serie se guarda en centésimas. */
private const val CENTESIMAS_POR_KG = 100L

/**
 * Volumen total de [series] en kg, redondeado al kg (spec 8.6): la suma de `peso × repeticiones` de todas las
 * series registradas, también las pendientes o rechazadas. Una serie con peso 0 no suma. Se acumula en
 * centésimas y se redondea una sola vez al final (la mitad sube), así el redondeo no se arrastra serie a serie.
 */
fun volumenTotalKg(series: List<SerieRegistrada>): Int {
    val centesimas = series.sumOf { it.pesoCentesimasKg.toLong() * it.repeticiones }
    return ((centesimas + CENTESIMAS_POR_KG / 2) / CENTESIMAS_POR_KG).toInt()
}

/**
 * Cuánto duró el entrenamiento: `finalizadoEn - iniciadoEn` (spec 8.6). Si el reloj del celular se corrió y
 * da negativo, es [Duration.ZERO]: una duración negativa no tiene sentido y no tiene que romper el resumen.
 */
fun duracionDeSesion(iniciadoEn: Instant, finalizadoEn: Instant): Duration =
    Duration.between(iniciadoEn, finalizadoEn).takeIf { !it.isNegative } ?: Duration.ZERO
