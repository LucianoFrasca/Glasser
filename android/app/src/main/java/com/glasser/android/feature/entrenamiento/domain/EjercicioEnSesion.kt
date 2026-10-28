package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina

/** De dónde sale un ejercicio de la sesión (D-37, D-96). */
enum class OrigenDeEjercicio {
    /** El de la copia del día, tal como lo planificó el coach. */
    PLANIFICADO,

    /** El alumno cambió un planificado por otro ejercicio del catálogo. Ocupa su lugar y hereda su objetivo. */
    REEMPLAZO,

    /** El alumno lo sumó a la sesión. No tiene objetivo de series y va después de los del día. */
    EXTRA,
}

/** Series y rango de repeticiones que pide un ejercicio. Un extra no tiene. */
data class ObjetivoDeEjercicio(
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
)

/**
 * Un ejercicio de la sesión, sea de la copia del día, un reemplazo o un extra (D-37, D-96). Es lo que lista
 * Sesión y lo que referencia [NuevaSerie].
 *
 * - [id]: identifica al ejercicio dentro de la sesión. Para un planificado y para su reemplazo es el id del
 *   ejercicio de la rutina ([ejercicioRutinaId]), así que reemplazar no cambia la referencia; para un extra es
 *   un UUID del dispositivo.
 * - [ejercicioId], [nombre] y [grupoMuscular]: el ejercicio del catálogo que se hace.
 * - [ejercicioRutinaId]: el ejercicio planificado que ocupa, o `null` si es un extra. Es lo que la serie
 *   manda al backend (D-44).
 * - [reemplazaA]: en un reemplazo, el nombre del planificado; `null` en los otros.
 * - [objetivo]: `null` en un extra, que no tiene objetivo de series.
 * - [cargaSugeridaKg] y [nota]: las del coach, solo en un planificado (eran para ese ejercicio).
 */
data class EjercicioEnSesion(
    val id: String,
    val origen: OrigenDeEjercicio,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val ejercicioRutinaId: String?,
    val reemplazaA: String?,
    val objetivo: ObjetivoDeEjercicio?,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
    val nota: String?,
) {

    /**
     * Si [serie] es de este ejercicio. Las de un planificado o su reemplazo llevan su [ejercicioRutinaId]; las de
     * un extra no llevan ninguno y se reconocen por el ejercicio del catálogo, que no se repite entre los extras
     * de una sesión (D-96).
     */
    fun incluye(serie: SerieRegistrada): Boolean =
        if (ejercicioRutinaId != null) {
            serie.ejercicioRutinaId == ejercicioRutinaId
        } else {
            serie.ejercicioRutinaId == null && serie.ejercicioId == ejercicioId
        }
}

/** El ejercicio de la sesión al que pertenece [serie], o `null` si no es de ninguno. */
fun List<EjercicioEnSesion>.deLaSerie(serie: SerieRegistrada): EjercicioEnSesion? = firstOrNull { it.incluye(serie) }

/**
 * Un ejercicio que el alumno cambió o sumó en una sesión, tal como está guardado (D-96). Con [ejercicioRutinaId]
 * es el reemplazo de ese planificado; sin él, un extra. [seriesObjetivo] y [descansoSegundos] son los que se
 * fijaron al guardarlo: los del planificado en un reemplazo, y ninguno y [DESCANSO_DE_UN_EXTRA] en un extra (un
 * extra nunca tiene objetivo, aunque la fila tuviera series). [orden] ordena los extras entre sí.
 */
data class CambioDeEjercicio(
    val id: String,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val ejercicioRutinaId: String?,
    val orden: Int,
    val seriesObjetivo: Int?,
    val descansoSegundos: Int,
)

/** Descanso de un ejercicio extra: no lo planificó el coach (D-96). */
const val DESCANSO_DE_UN_EXTRA: Int = 90

/**
 * Los ejercicios de la sesión (D-96): los [planificados] de la copia del día en su orden, cada uno cambiado por
 * su reemplazo si lo tiene, y después los extras por su orden. Un reemplazo toma el rango de repeticiones del
 * planificado y sus propias series y descanso; no hereda la carga sugerida ni la nota. Un cambio que apunta a un
 * planificado que no está en la copia se ignora.
 */
fun ejerciciosDeLaSesion(
    planificados: List<EjercicioDeRutina>,
    cambios: List<CambioDeEjercicio>,
): List<EjercicioEnSesion> {
    val reemplazos = cambios.filter { it.ejercicioRutinaId != null }.associateBy { it.ejercicioRutinaId }
    val delDia = planificados.map { planificado ->
        reemplazos[planificado.id]?.let { planificado.reemplazadoPor(it) } ?: planificado.comoPlanificado()
    }
    val extras = cambios.filter { it.ejercicioRutinaId == null }
        .sortedWith(compareBy({ it.orden }, { it.id }))
        .map { it.comoExtra() }
    return delDia + extras
}

private fun EjercicioDeRutina.comoPlanificado() = EjercicioEnSesion(
    id = id,
    origen = OrigenDeEjercicio.PLANIFICADO,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    ejercicioRutinaId = id,
    reemplazaA = null,
    objetivo = ObjetivoDeEjercicio(series, repeticionesMin, repeticionesMax),
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)

private fun EjercicioDeRutina.reemplazadoPor(cambio: CambioDeEjercicio) = EjercicioEnSesion(
    id = id,
    origen = OrigenDeEjercicio.REEMPLAZO,
    ejercicioId = cambio.ejercicioId,
    nombre = cambio.nombre,
    grupoMuscular = cambio.grupoMuscular,
    ejercicioRutinaId = id,
    reemplazaA = nombre,
    objetivo = cambio.seriesObjetivo?.let { ObjetivoDeEjercicio(it, repeticionesMin, repeticionesMax) },
    descansoSegundos = cambio.descansoSegundos,
    cargaSugeridaKg = null,
    pideRir = pideRir,
    nota = null,
)

private fun CambioDeEjercicio.comoExtra() = EjercicioEnSesion(
    id = id,
    origen = OrigenDeEjercicio.EXTRA,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    ejercicioRutinaId = null,
    reemplazaA = null,
    objetivo = null,
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = null,
    pideRir = false,
    nota = null,
)
