package com.glasser.android.feature.entrenamiento.domain

/**
 * Series hechas de un ejercicio de la sesión ([EjercicioEnSesion.id]) frente a su objetivo. Un extra no tiene
 * objetivo ([seriesObjetivo] `null`): nunca le faltan series ni está completo.
 */
data class ProgresoDeEjercicio(
    val ejercicioEnSesionId: String,
    val seriesObjetivo: Int?,
    val seriesHechas: Int,
) {
    /** Con las series extra ya se cumplió el objetivo: no pasa a "faltan" ni deja de estar completo. */
    val completo: Boolean get() = seriesObjetivo != null && seriesHechas >= seriesObjetivo

    val faltan: Int get() = seriesObjetivo?.let { (it - seriesHechas).coerceAtLeast(0) } ?: 0
}

/**
 * Avance de una sesión (spec 3.4 y 5.3). [seriesRegistradas] cuenta todas las series de la sesión
 * (también las pendientes o rechazadas, no las deshechas) y puede superar a [seriesPlanificadas] si el
 * alumno hizo series extra o ejercicios extra.
 */
data class ProgresoDeSesion(
    val ejercicios: List<ProgresoDeEjercicio>,
    val seriesRegistradas: Int,
) {
    /** Las series que piden los ejercicios con objetivo (los del día y sus reemplazos). */
    val seriesPlanificadas: Int get() = ejercicios.sumOf { it.seriesObjetivo ?: 0 }

    /** Series que le faltan al alumno para cumplir el día; las extra de un ejercicio no compensan a otro. */
    val seriesQueFaltan: Int get() = ejercicios.sumOf { it.faltan }

    /**
     * Posición del ejercicio actual: el primero, en el orden de la sesión, al que todavía le faltan series.
     * Un extra nunca es el actual. `null` si no queda ninguna por hacer.
     */
    val indiceDelActual: Int? get() = ejercicios.indexOfFirst { it.faltan > 0 }.takeIf { it >= 0 }

    /**
     * La próxima serie que toca, para el "Siguiente" del cronómetro (spec 7.8): la siguiente del
     * ejercicio actual. `null` si no queda ninguna por hacer.
     */
    val siguiente: SiguienteSerie?
        get() = indiceDelActual?.let { ejercicios[it].proximaSerie() }

    /**
     * El "Siguiente" del cronómetro tras registrar una serie del ejercicio [ejercicioEnSesionId] (spec 7.8,
     * D-94): si ese ejercicio sigue incompleto, la que le toca a él, aunque haya otro anterior sin terminar; si
     * es un extra, su serie siguiente, porque no tiene objetivo que lo dé por terminado (D-96); si no, o si no es
     * de la sesión, el primero incompleto ([siguiente]). Si no queda nada por hacer y ese ejercicio ya pasó su
     * objetivo (la serie fue una serie extra), su serie siguiente sin total, como en un extra (spec 13.5, D-100).
     * `null` solo cuando la serie cumplió el último objetivo pendiente del día.
     */
    fun siguienteTras(ejercicioEnSesionId: String?): SiguienteSerie? {
        val propio = ejercicios.firstOrNull { it.ejercicioEnSesionId == ejercicioEnSesionId }
        return propio?.takeIf { it.seriesObjetivo == null || it.faltan > 0 }?.proximaSerie()
            ?: siguiente
            ?: propio?.takeIf { it.pasoElObjetivo }?.proximaSerie()?.copy(de = null)
    }
}

/** Ya hizo más series que las que pide su objetivo: la última fue una serie extra (spec 5.6). */
private val ProgresoDeEjercicio.pasoElObjetivo: Boolean
    get() = seriesObjetivo != null && seriesHechas > seriesObjetivo

private fun ProgresoDeEjercicio.proximaSerie() =
    SiguienteSerie(ejercicioEnSesionId, numero = seriesHechas + 1, de = seriesObjetivo)

/**
 * La serie [numero] (desde 1) del ejercicio de la sesión [ejercicioEnSesionId], de [de] que pide su objetivo, o
 * `null` si no hay un total que mostrar: en un extra, que no tiene objetivo, y en la serie extra de un planificado
 * cuando ya no queda nada pendiente. Si [ejercicioEnSesionId] no es el de la serie recién registrada, cambia de
 * ejercicio ("Siguiente: {ejercicio}" y "Serie 1 de {n}").
 */
data class SiguienteSerie(
    val ejercicioEnSesionId: String,
    val numero: Int,
    val de: Int?,
)

/** El avance de [series] sobre los [ejercicios] de la sesión ([ejerciciosDeLaSesion]), en el mismo orden. */
fun progresoDeSesion(ejercicios: List<EjercicioEnSesion>, series: List<SerieRegistrada>): ProgresoDeSesion =
    ProgresoDeSesion(
        ejercicios = ejercicios.map { ejercicio ->
            ProgresoDeEjercicio(
                ejercicioEnSesionId = ejercicio.id,
                seriesObjetivo = ejercicio.objetivo?.series,
                seriesHechas = series.count(ejercicio::incluye),
            )
        },
        seriesRegistradas = series.size,
    )
