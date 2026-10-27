package com.glasser.android.feature.entrenamiento.ui

import java.time.Duration

/** Cada cuántos dígitos va un punto de miles. */
private const val DIGITOS_POR_GRUPO = 3

private const val MINUTOS_POR_HORA = 60

/** "4320" pasa a "4.320": punto de miles, sin depender del idioma del celular. */
fun formatearVolumen(kg: Int): String =
    kg.toString().reversed().chunked(DIGITOS_POR_GRUPO).joinToString(".").reversed()

/** La duración del entrenamiento como la muestra el resumen (spec 8.8), todavía sin texto. */
sealed interface DuracionDelResumen {

    /** No llegó al minuto. */
    data object MenosDeUnMinuto : DuracionDelResumen

    /** De 1 a 59 minutos. */
    data class Minutos(val minutos: Int) : DuracionDelResumen

    /** Desde 60 minutos: "1 h 0 min", "2 h 5 min". */
    data class HorasYMinutos(val horas: Int, val minutos: Int) : DuracionDelResumen
}

/** Redondea hacia abajo al minuto: 59 s es "Menos de 1 min" y 61 min es "1 h 1 min". */
fun duracionDelResumen(duracion: Duration): DuracionDelResumen {
    val minutosTotales = duracion.toMinutes().toInt()
    return when {
        minutosTotales < 1 -> DuracionDelResumen.MenosDeUnMinuto
        minutosTotales < MINUTOS_POR_HORA -> DuracionDelResumen.Minutos(minutosTotales)
        else -> DuracionDelResumen.HorasYMinutos(minutosTotales / MINUTOS_POR_HORA, minutosTotales % MINUTOS_POR_HORA)
    }
}
