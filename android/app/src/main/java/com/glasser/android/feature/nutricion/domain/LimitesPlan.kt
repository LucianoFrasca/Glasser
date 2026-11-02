package com.glasser.android.feature.nutricion.domain

/**
 * Límites del plan de alimentación que arma el coach: los de `LimitesPlanAlimentacion` del backend (RF-03).
 * Es el único lugar donde viven en Android; si el backend los cambia, cambia esto. Los rangos son inclusivos.
 */
object LimitesPlan {

    /** Días de la semana por plan, sin repetir. */
    val DIAS: IntRange = 1..7

    /** Comidas por día: 0 es válido (un día de descanso). */
    const val COMIDAS_POR_DIA_MAX: Int = 8

    /** Largo máximo del nombre de una comida, sin los espacios de las puntas. */
    const val NOMBRE_COMIDA_MAX: Int = 60

    /** Alimentos por comida. */
    val ALIMENTOS_POR_COMIDA: IntRange = 1..20

    /** 9999,99 porciones en centésimas: la cota de `NUMERIC(6,2)`. La mínima es 0,01. */
    const val CANTIDAD_MAX_CENTESIMAS: Long = 999_999L

    /** Decimales que admite una cantidad. */
    const val CANTIDAD_DECIMALES: Int = 2
}

/** `true` si [centesimas] es una cantidad válida del plan: mayor que 0 y hasta 9999,99. */
fun esCantidadDelPlanValida(centesimas: Long): Boolean = centesimas in 1..LimitesPlan.CANTIDAD_MAX_CENTESIMAS

/** Lo que resulta de leer el texto de una cantidad que tipeó el coach (spec 7.4). */
sealed interface LecturaDeCantidad {

    /** Cantidad válida, en centésimas (`150` = 1,5). */
    data class Valida(val centesimas: Long) : LecturaDeCantidad

    /** El campo está vacío o solo tiene espacios. */
    data object Vacia : LecturaDeCantidad

    /** No es un número con coma decimal y hasta 2 decimales: "1.5", "1,555", "-1", "abc". */
    data object FormatoInvalido : LecturaDeCantidad

    /** Es 0 (o 0,00). */
    data object Cero : LecturaDeCantidad

    /** Pasa de 9999,99. */
    data object ExcedeMaximo : LecturaDeCantidad
}

/** Dígitos ASCII, y opcionalmente una coma con 1 o 2 decimales. El punto no es separador (spec 13, pregunta 13). */
private val FORMATO_CANTIDAD = Regex("^([0-9]+)(?:,([0-9]{1,${LimitesPlan.CANTIDAD_DECIMALES}}))?$")

/** Dígitos enteros que puede tener una cantidad válida (9999). */
private const val CANTIDAD_DIGITOS_ENTEROS = 4

/**
 * Lee una cantidad en formato es-AR (coma decimal, sin separador de miles), sin los espacios de las puntas.
 * Primero el formato, después el rango: "1.5" es [LecturaDeCantidad.FormatoInvalido] aunque 1,5 sea válido.
 */
fun leerCantidad(texto: String): LecturaDeCantidad {
    val limpio = texto.trim()
    if (limpio.isEmpty()) return LecturaDeCantidad.Vacia
    val grupos = FORMATO_CANTIDAD.matchEntire(limpio)?.groupValues ?: return LecturaDeCantidad.FormatoInvalido
    val entero = grupos[1].trimStart('0')
    // Con más de 4 dígitos ya no entra en el rango; se corta antes de convertir para no desbordar el Long.
    if (entero.length > CANTIDAD_DIGITOS_ENTEROS) return LecturaDeCantidad.ExcedeMaximo
    val centesimas = (entero.toLongOrNull() ?: 0L) * 100 + grupos[2].padEnd(LimitesPlan.CANTIDAD_DECIMALES, '0').toLong()
    return when {
        centesimas == 0L -> LecturaDeCantidad.Cero
        centesimas > LimitesPlan.CANTIDAD_MAX_CENTESIMAS -> LecturaDeCantidad.ExcedeMaximo
        else -> LecturaDeCantidad.Valida(centesimas)
    }
}
