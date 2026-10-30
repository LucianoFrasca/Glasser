package com.glasser.android.feature.nutricion.domain

/**
 * Calorías y macros en centésimas (`22550` = 225,50), como `Long`: sin errores de punto flotante al
 * multiplicar, sumar o comparar con lo que calcula el backend (D-73, D-102). Nunca negativos.
 */
data class Macros(
    val kcalCentesimas: Long,
    val proteinasCentesimas: Long,
    val carbohidratosCentesimas: Long,
    val grasasCentesimas: Long,
) {
    init {
        require(kcalCentesimas >= 0 && proteinasCentesimas >= 0 && carbohidratosCentesimas >= 0 && grasasCentesimas >= 0) {
            "Los macros no pueden ser negativos"
        }
    }

    operator fun plus(otro: Macros): Macros = Macros(
        kcalCentesimas = kcalCentesimas + otro.kcalCentesimas,
        proteinasCentesimas = proteinasCentesimas + otro.proteinasCentesimas,
        carbohidratosCentesimas = carbohidratosCentesimas + otro.carbohidratosCentesimas,
        grasasCentesimas = grasasCentesimas + otro.grasasCentesimas,
    )

    companion object {
        val CERO = Macros(0, 0, 0, 0)
    }
}

/**
 * Réplica de `CalculoDeMacros` del backend (regla 5, D-73): los macros de una cantidad son
 * `cantidad × macros de la porción`, redondeados a 2 decimales con HALF_UP, y un total es la suma de
 * esos valores ya redondeados. Con centésimas: `round(cantidad × macro / 100)`, exacto en `Long`.
 */
object CalculoDeMacros {

    /** Macros de [cantidadCentesimas] porciones (`150` = 1,5) de una porción con [porcion]. */
    fun macrosDe(porcion: Macros, cantidadCentesimas: Long): Macros = Macros(
        kcalCentesimas = multiplicar(cantidadCentesimas, porcion.kcalCentesimas),
        proteinasCentesimas = multiplicar(cantidadCentesimas, porcion.proteinasCentesimas),
        carbohidratosCentesimas = multiplicar(cantidadCentesimas, porcion.carbohidratosCentesimas),
        grasasCentesimas = multiplicar(cantidadCentesimas, porcion.grasasCentesimas),
    )

    /** Suma de valores ya redondeados (D-73): lo que ve el alumno suma exactamente el total. */
    fun sumar(valores: Iterable<Macros>): Macros = valores.fold(Macros.CERO, Macros::plus)

    /**
     * `cantidad × macro` tiene 4 decimales; dividir por 100 sumando la mitad es HALF_UP para valores no
     * negativos. `multiplyExact` falla antes que desbordar en silencio.
     */
    private fun multiplicar(cantidadCentesimas: Long, macroCentesimas: Long): Long {
        require(cantidadCentesimas >= 0) { "La cantidad no puede ser negativa" }
        return (Math.multiplyExact(cantidadCentesimas, macroCentesimas) + 50) / 100
    }
}
