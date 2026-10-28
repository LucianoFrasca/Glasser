package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.CopiaDia
import com.glasser.android.feature.entrenamiento.data.EjercicioCopiado
import com.glasser.android.feature.entrenamiento.data.EntrenamientoEntity
import com.glasser.android.feature.entrenamiento.data.EstadoEntrenamiento
import com.glasser.android.feature.entrenamiento.data.SerieEntity

/**
 * Copia del día para los tests del descanso: press de 2 series con 90 s de descanso y remo de 1 serie
 * sin descanso.
 */
val COPIA_DIA_PARA_DESCANSO = CopiaDia(
    ejercicios = listOf(
        EjercicioCopiado(
            id = "er-press", ejercicioId = "ej-press", nombre = "Press", grupoMuscular = "Pecho", series = 2,
            repeticionesMin = 8, repeticionesMax = 12, descansoSegundos = 90, cargaSugeridaKg = null, pideRir = false,
            nota = null,
        ),
        EjercicioCopiado(
            id = "er-remo", ejercicioId = "ej-remo", nombre = "Remo", grupoMuscular = "Espalda", series = 1,
            repeticionesMin = 8, repeticionesMax = 12, descansoSegundos = 0, cargaSugeridaKg = null, pideRir = false,
            nota = null,
        ),
    ),
)

fun sesionParaDescanso(id: String, alumnoId: String, estado: String = EstadoEntrenamiento.EN_CURSO) = EntrenamientoEntity(
    id = id,
    alumnoId = alumnoId,
    diaRutinaId = "dia-1",
    versionRutina = 1,
    diaOrden = 0,
    diaNombre = "Pecho",
    copiaDia = COPIA_DIA_PARA_DESCANSO,
    estado = estado,
    iniciadoEnMillis = 0L,
    finalizadoEnMillis = if (estado == EstadoEntrenamiento.FINALIZADO) 1_000L else null,
)

fun serieParaDescanso(id: String, entrenamientoId: String, alumnoId: String, ejercicioRutinaId: String, orden: Int) =
    SerieEntity(
        id = id,
        entrenamientoId = entrenamientoId,
        alumnoId = alumnoId,
        ejercicioId = "cat-$ejercicioRutinaId",
        ejercicioRutinaId = ejercicioRutinaId,
        orden = orden,
        pesoCentesimasKg = 6_000,
        repeticiones = 10,
        rir = null,
        realizadaEnMillis = orden.toLong(),
    )
