package com.glasser.android.feature.rutinas.domain

/**
 * Rangos válidos del borrador de rutina, pasos de los steppers y valores con los que arranca un
 * ejercicio recién agregado. Es el único lugar donde viven en Android: la validación ([validar]) y la
 * UI los leen de acá. Los rangos son los del backend (`LimitesRutina` de `domain/rutina/dto`, D-39);
 * si el backend los cambia, cambia esto. Todos los rangos son inclusivos.
 */
object LimitesRutina {

    /** Días por rutina. */
    val DIAS: IntRange = 1..7

    /** Ejercicios por día. */
    val EJERCICIOS_POR_DIA: IntRange = 1..20

    /** Largo máximo del nombre de un día, sin contar los espacios de los extremos. */
    const val NOMBRE_DIA_MAXIMO: Int = 60

    /** Series objetivo por ejercicio. */
    val SERIES: IntRange = 1..10

    /**
     * Rango válido para las repeticiones mínimas y para las máximas, con `mínimo <= máximo`. Un número
     * fijo de repeticiones se carga con las dos iguales (D-39).
     */
    val REPETICIONES: IntRange = 1..100

    /** Descanso entre series, en segundos. 0 permite series seguidas (biserie). */
    val DESCANSO_SEGUNDOS: IntRange = 0..600

    /** Paso del stepper de descanso, en segundos. */
    const val PASO_DESCANSO_SEGUNDOS: Int = 15

    /**
     * Carga sugerida máxima, en kg. La carga es opcional: `null` es "sin sugerencia" y 0 es una carga
     * de 0 kg, no lo mismo (D-39). Si hay valor, va de 0 a este máximo con
     * [CARGA_SUGERIDA_DECIMALES] decimales como máximo.
     */
    const val CARGA_SUGERIDA_MAXIMA_KG: Double = 999.99

    /** Decimales permitidos en la carga sugerida. */
    const val CARGA_SUGERIDA_DECIMALES: Int = 2

    /** Paso del stepper de carga sugerida, en kg. */
    const val PASO_CARGA_SUGERIDA_KG: Double = 2.5

    /** Largo máximo de la nota del ejercicio, sin contar los espacios de los extremos. */
    const val NOTA_MAXIMO: Int = 200

    /**
     * Valores iniciales de un ejercicio recién agregado al día. Las repeticiones arrancan como número
     * fijo: mínimo y máximo iguales a [REPETICIONES_INICIAL].
     */
    const val SERIES_INICIAL: Int = 3
    const val REPETICIONES_INICIAL: Int = 10
    const val DESCANSO_SEGUNDOS_INICIAL: Int = 90
}
