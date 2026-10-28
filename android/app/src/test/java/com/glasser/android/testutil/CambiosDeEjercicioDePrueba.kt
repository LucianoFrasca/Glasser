package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.domain.CambioDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.DESCANSO_DE_UN_EXTRA
import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina

/** Un ejercicio de la copia del día (el de la rutina), con su ejercicio del catálogo `cat-{id}`. */
fun planificado(
    id: String,
    series: Int = 3,
    repeticionesMin: Int = 8,
    repeticionesMax: Int = 12,
    descansoSegundos: Int = 90,
    cargaSugeridaKg: Double? = 60.0,
    pideRir: Boolean = true,
    nota: String? = "Pausa abajo",
) = EjercicioDeRutina(
    id = id,
    ejercicioId = "cat-$id",
    nombre = "Ejercicio $id",
    grupoMuscular = "Pecho",
    series = series,
    repeticionesMin = repeticionesMin,
    repeticionesMax = repeticionesMax,
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)

/** El reemplazo guardado del planificado [ejercicioRutinaId] por [ejercicioId]. */
fun reemplazo(
    ejercicioRutinaId: String,
    ejercicioId: String,
    seriesObjetivo: Int? = 3,
    descansoSegundos: Int = 90,
    orden: Int = 0,
) = CambioDeEjercicio(
    id = "r-$ejercicioRutinaId",
    ejercicioId = ejercicioId,
    nombre = "Reemplazo $ejercicioId",
    grupoMuscular = "Espalda",
    ejercicioRutinaId = ejercicioRutinaId,
    orden = orden,
    seriesObjetivo = seriesObjetivo,
    descansoSegundos = descansoSegundos,
)

/** Un extra guardado, como lo deja el repositorio: sin objetivo y con el descanso de un extra. */
fun extraGuardado(id: String, ejercicioId: String, orden: Int) = CambioDeEjercicio(
    id = id,
    ejercicioId = ejercicioId,
    nombre = "Extra $ejercicioId",
    grupoMuscular = "Espalda",
    ejercicioRutinaId = null,
    orden = orden,
    seriesObjetivo = null,
    descansoSegundos = DESCANSO_DE_UN_EXTRA,
)
