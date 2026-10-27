package com.glasser.android.feature.entrenamiento.ui

/** Decimales que admite un peso (centésimas de kg). */
private const val DECIMALES_DEL_PESO = 2

/** Dígitos enteros que se leen: con más ya no entra en el rango, y evita desbordar el `Int`. */
private const val DIGITOS_ENTEROS_DEL_PESO = 6

/**
 * Largo máximo de lo que se acepta tipear en un campo numérico. No filtra caracteres: lo que no es un número
 * se ve y el campo lo marca como error, así lo que se ve en el campo es siempre lo que tiene el ViewModel.
 */
internal const val LARGO_MAXIMO_DEL_TEXTO = 20

/** Lo que el alumno tipeó en el campo de peso, ya interpretado. */
internal sealed interface PesoTipeado {

    /** Campo vacío (o solo con la coma): todavía no cargó el peso. No es 0. */
    data object Vacio : PesoTipeado

    /** Un número con hasta 2 decimales. Todavía puede estar fuera del rango de [com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento]. */
    data class Valido(val centesimasKg: Int) : PesoTipeado

    /** No es un número, tiene más de 2 decimales o es demasiado grande. */
    data object Invalido : PesoTipeado
}

/** "60" para 6000, "62,5" para 6250 y "62,05" para 6205: coma decimal, sin ceros de más. */
internal fun formatearPeso(centesimasKg: Int): String {
    val entero = centesimasKg / 100
    val decimales = centesimasKg % 100
    return when {
        decimales == 0 -> entero.toString()
        decimales % 10 == 0 -> "$entero,${decimales / 10}"
        else -> "$entero,${decimales.toString().padStart(DECIMALES_DEL_PESO, '0')}"
    }
}

/** Interpreta el texto del campo de peso. Acepta coma o punto como separador decimal. */
internal fun interpretarPeso(texto: String): PesoTipeado {
    val limpio = texto.trim().replace(',', '.')
    if (limpio.isEmpty() || limpio == ".") return PesoTipeado.Vacio
    val partes = limpio.split('.')
    if (partes.size > 2 || partes.any { parte -> !parte.all { it.isDigit() } }) return PesoTipeado.Invalido
    val entero = partes[0]
    val decimales = partes.getOrElse(1) { "" }
    if (entero.length > DIGITOS_ENTEROS_DEL_PESO || decimales.length > DECIMALES_DEL_PESO) return PesoTipeado.Invalido
    val centesimas = (entero.toIntOrNull() ?: 0) * 100 + decimales.padEnd(DECIMALES_DEL_PESO, '0').toInt()
    return PesoTipeado.Valido(centesimas)
}
