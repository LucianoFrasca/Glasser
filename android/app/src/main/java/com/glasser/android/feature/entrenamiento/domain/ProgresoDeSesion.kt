package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina

/** Series hechas de un ejercicio de la copia del día frente a las que planificó el coach. */
data class ProgresoDeEjercicio(
    val ejercicioRutinaId: String,
    val seriesPlanificadas: Int,
    val seriesHechas: Int,
) {
    /** Con las series extra ya se cumplió el objetivo: no pasa a "faltan" ni deja de estar completo. */
    val completo: Boolean get() = seriesHechas >= seriesPlanificadas

    val faltan: Int get() = (seriesPlanificadas - seriesHechas).coerceAtLeast(0)
}

/**
 * Avance de una sesión (spec 3.4 y 5.3). [seriesRegistradas] cuenta todas las series de la sesión
 * (también las pendientes o rechazadas, no las deshechas) y puede superar a [seriesPlanificadas] si el
 * alumno hizo series extra.
 */
data class ProgresoDeSesion(
    val ejercicios: List<ProgresoDeEjercicio>,
    val seriesRegistradas: Int,
) {
    val seriesPlanificadas: Int get() = ejercicios.sumOf { it.seriesPlanificadas }

    /** Series que le faltan al alumno para cumplir el día; las extra de un ejercicio no compensan a otro. */
    val seriesQueFaltan: Int get() = ejercicios.sumOf { it.faltan }

    /**
     * Posición del ejercicio actual: el primero, en orden de rutina, que todavía tiene series sin
     * completar. `null` si no queda ninguna por hacer.
     */
    val indiceDelActual: Int? get() = ejercicios.indexOfFirst { !it.completo }.takeIf { it >= 0 }

    /**
     * La próxima serie que toca, para el "Siguiente" del cronómetro (spec 7.8): la siguiente del
     * ejercicio actual. `null` si no queda ninguna por hacer.
     */
    val siguiente: SiguienteSerie?
        get() = indiceDelActual?.let { ejercicios[it].proximaSerie() }

    /**
     * El "Siguiente" del cronómetro tras registrar una serie de [ejercicioRutinaId] (spec 7.8): si ese
     * ejercicio sigue incompleto, la que le toca a él, aunque haya otro anterior sin terminar; si no, o si
     * no es de la copia del día, el primero incompleto ([siguiente]).
     */
    fun siguienteTras(ejercicioRutinaId: String?): SiguienteSerie? =
        ejercicios.firstOrNull { it.ejercicioRutinaId == ejercicioRutinaId && !it.completo }?.proximaSerie()
            ?: siguiente
}

private fun ProgresoDeEjercicio.proximaSerie() =
    SiguienteSerie(ejercicioRutinaId, numero = seriesHechas + 1, de = seriesPlanificadas)

/**
 * La serie [numero] de [de] (desde 1) del ejercicio [ejercicioRutinaId] de la copia del día. Si
 * [ejercicioRutinaId] no es el de la serie recién registrada, cambia de ejercicio ("Siguiente:
 * {ejercicio}" y "Serie 1 de {n}").
 */
data class SiguienteSerie(
    val ejercicioRutinaId: String,
    val numero: Int,
    val de: Int,
)

/** El avance de [series] sobre los [ejercicios] de la copia del día, en el mismo orden. */
fun progresoDeSesion(ejercicios: List<EjercicioDeRutina>, series: List<SerieRegistrada>): ProgresoDeSesion =
    ProgresoDeSesion(
        ejercicios = ejercicios.map { ejercicio ->
            ProgresoDeEjercicio(
                ejercicioRutinaId = ejercicio.id,
                seriesPlanificadas = ejercicio.series,
                seriesHechas = series.count { it.ejercicioRutinaId == ejercicio.id },
            )
        },
        seriesRegistradas = series.size,
    )
