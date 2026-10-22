package com.glasser.android.feature.rutinas.domain

/**
 * Rangos válidos del borrador de rutina, pasos de los steppers y valores con los que arranca un
 * ejercicio recién agregado. Es el único lugar donde viven: la validación ([validar]) y la UI los
 * leen de acá. Salen de `docs/diseno/rutinas.md` §0.5; si esa tabla cambia, cambia esto. Todos los
 * rangos son inclusivos.
 */
object LimitesRutina {

    /** Días por rutina. */
    val DIAS: IntRange = 1..7

    /** Ejercicios por día. */
    val EJERCICIOS_POR_DIA: IntRange = 1..15

    /** Largo máximo del nombre de un día, sin contar los espacios de los extremos. */
    const val NOMBRE_DIA_MAXIMO: Int = 40

    /** Series objetivo por ejercicio. */
    val SERIES: IntRange = 1..10

    /** Repeticiones objetivo por serie. */
    val REPETICIONES: IntRange = 1..50

    /** Descanso entre series, en segundos. 0 permite series seguidas (biserie). */
    val DESCANSO_SEGUNDOS: IntRange = 0..600

    /** Paso del stepper de descanso, en segundos. */
    const val PASO_DESCANSO_SEGUNDOS: Int = 15

    /**
     * Carga sugerida máxima, en kg. La carga es opcional: `null` es "sin sugerencia". Si hay valor,
     * tiene que ser mayor a 0 (nunca se guarda 0) y tener como máximo [CARGA_SUGERIDA_DECIMALES]
     * decimales.
     */
    const val CARGA_SUGERIDA_MAXIMA_KG: Double = 500.0

    /** Decimales permitidos en la carga sugerida. */
    const val CARGA_SUGERIDA_DECIMALES: Int = 1

    /** Paso del stepper de carga sugerida, en kg. */
    const val PASO_CARGA_SUGERIDA_KG: Double = 2.5

    /** Valores iniciales de un ejercicio recién agregado al día. */
    const val SERIES_INICIAL: Int = 3
    const val REPETICIONES_INICIAL: Int = 10
    const val DESCANSO_SEGUNDOS_INICIAL: Int = 90
}
