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
}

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
