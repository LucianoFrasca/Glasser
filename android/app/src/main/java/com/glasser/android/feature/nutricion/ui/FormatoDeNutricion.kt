package com.glasser.android.feature.nutricion.ui

import android.content.res.Resources
import com.glasser.android.R
import com.glasser.android.feature.nutricion.domain.Macros

/** Largo máximo de lo que se acepta tipear en un campo de cantidad. No filtra caracteres: lo inválido se ve y se marca. */
internal const val LARGO_MAXIMO_DE_LA_CANTIDAD = 12

/** Dígitos enteros que se leen: con más ya no entra en el rango y se evita desbordar el `Long`. */
private const val DIGITOS_ENTEROS_DE_LA_CANTIDAD = 7

/** Decimales que admite una cantidad (centésimas). */
private const val DECIMALES_DE_LA_CANTIDAD = 2

/** Centésimas a unidades enteras, redondeando hacia arriba la mitad (valores no negativos). */
internal fun redondear(centesimas: Long): Long = (centesimas + 50) / 100

/** "1.240": punto como separador de miles, como se lee en Argentina. Siempre agrupa, sin depender del dispositivo. */
internal fun conMiles(valor: Long): String {
    val digitos = valor.toString().removePrefix("-")
    val agrupado = digitos.reversed().chunked(3).joinToString(".").reversed()
    return if (valor < 0) "-$agrupado" else agrupado
}

/** Un valor en centésimas como entero redondeado y con miles: `124_000` es "1.240". */
internal fun enteroConMiles(centesimas: Long): String = conMiles(redondear(centesimas))

/** "150", "1,5" o "1,25": coma decimal, sin ceros de más. */
internal fun formatearCentesimas(centesimas: Long): String {
    val entero = centesimas / 100
    val decimales = (centesimas % 100).toInt()
    return when {
        decimales == 0 -> entero.toString()
        decimales % 10 == 0 -> "$entero,${decimales / 10}"
        else -> "$entero,${decimales.toString().padStart(DECIMALES_DE_LA_CANTIDAD, '0')}"
    }
}

/**
 * Interpreta lo que el alumno tipeó en un campo de cantidad, en centésimas de la unidad visible. Acepta coma o
 * punto. `null` si está vacío, no es un número o tiene más de 2 decimales.
 */
internal fun interpretarCentesimas(texto: String): Long? {
    val limpio = texto.trim().replace(',', '.')
    if (limpio.isEmpty() || limpio == ".") return null
    val partes = limpio.split('.')
    if (partes.size > 2 || partes.any { parte -> !parte.all { it.isDigit() } }) return null
    val entero = partes[0]
    val decimales = partes.getOrElse(1) { "" }
    if (entero.length > DIGITOS_ENTEROS_DE_LA_CANTIDAD || decimales.length > DECIMALES_DE_LA_CANTIDAD) return null
    return (entero.toLongOrNull() ?: 0L) * 100 + decimales.padEnd(DECIMALES_DE_LA_CANTIDAD, '0').toLong()
}

/** "520 kcal · P 38 · C 55 · G 14": enteros redondeados y siempre en este orden (spec 8). */
internal fun Resources.macrosEnLinea(macros: Macros): String = getString(
    R.string.nutricion_macros_linea,
    enteroConMiles(macros.kcalCentesimas),
    enteroConMiles(macros.proteinasCentesimas),
    enteroConMiles(macros.carbohidratosCentesimas),
    enteroConMiles(macros.grasasCentesimas),
)

/** Lo mismo para TalkBack: "520 kilocalorías, 38 de proteínas, 55 de carbohidratos, 14 de grasas". */
internal fun Resources.macrosHablados(macros: Macros): String = getString(
    R.string.nutricion_macros_hablado,
    enteroConMiles(macros.kcalCentesimas),
    enteroConMiles(macros.proteinasCentesimas),
    enteroConMiles(macros.carbohidratosCentesimas),
    enteroConMiles(macros.grasasCentesimas),
)
