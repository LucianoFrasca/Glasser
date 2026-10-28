package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.CopiaDia
import com.glasser.android.feature.entrenamiento.data.EjercicioCopiado
import com.glasser.android.feature.entrenamiento.data.EjercicioDeSesionEntity
import com.glasser.android.feature.entrenamiento.data.EntrenamientoEntity
import com.glasser.android.feature.entrenamiento.data.EstadoEntrenamiento
import com.glasser.android.feature.entrenamiento.data.SerieEntity

/** Copia de un día con un ejercicio, para las sesiones de los tests instrumentados. */
val COPIA_DIA_DE_PRUEBA = CopiaDia(
    ejercicios = listOf(
        EjercicioCopiado(
            id = "er-press", ejercicioId = "e-press", nombre = "Press de banca plano", grupoMuscular = "Pecho",
            series = 4, repeticionesMin = 8, repeticionesMax = 12, descansoSegundos = 90, cargaSugeridaKg = 60.5,
            pideRir = true, nota = null,
        ),
    ),
)

fun entrenamientoDePrueba(
    id: String,
    alumnoId: String,
    estado: String = EstadoEntrenamiento.EN_CURSO,
    diaOrden: Int = 0,
    iniciadoEnMillis: Long = 1_000L,
    finalizadoEnMillis: Long? = if (estado == EstadoEntrenamiento.FINALIZADO) iniciadoEnMillis + 3_600_000L else null,
) = EntrenamientoEntity(
    id = id,
    alumnoId = alumnoId,
    diaRutinaId = "dia-$diaOrden",
    versionRutina = 1,
    diaOrden = diaOrden,
    diaNombre = "Día ${diaOrden + 1}",
    copiaDia = COPIA_DIA_DE_PRUEBA,
    estado = estado,
    iniciadoEnMillis = iniciadoEnMillis,
    finalizadoEnMillis = finalizadoEnMillis,
)

fun serieDePrueba(
    id: String,
    entrenamientoId: String,
    alumnoId: String,
    orden: Int,
    ejercicioId: String = "e-press",
    pesoCentesimasKg: Int = 6_050,
    repeticiones: Int = 10,
    rir: Int? = null,
    realizadaEnMillis: Long = 2_000L + orden,
) = SerieEntity(
    id = id,
    entrenamientoId = entrenamientoId,
    alumnoId = alumnoId,
    ejercicioId = ejercicioId,
    ejercicioRutinaId = "er-press",
    orden = orden,
    pesoCentesimasKg = pesoCentesimasKg,
    repeticiones = repeticiones,
    rir = rir,
    realizadaEnMillis = realizadaEnMillis,
)

/** Un extra (sin [ejercicioRutinaId]) o el reemplazo de un planificado de la sesión [entrenamientoId] (D-96). */
fun ejercicioDeSesionDePrueba(
    id: String,
    entrenamientoId: String,
    alumnoId: String,
    ejercicioRutinaId: String? = null,
    ejercicioId: String = "e-remo",
    orden: Int = 1,
) = EjercicioDeSesionEntity(
    id = id,
    entrenamientoId = entrenamientoId,
    alumnoId = alumnoId,
    ejercicioId = ejercicioId,
    nombre = "Remo con barra",
    grupoMuscular = "Espalda",
    ejercicioRutinaId = ejercicioRutinaId,
    orden = orden,
    seriesObjetivo = if (ejercicioRutinaId == null) null else 4,
    descansoSegundos = 90,
)
