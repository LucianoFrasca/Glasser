package com.glasser.android.feature.rutinas.domain

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * Rutina que el coach está armando y todavía no guardó (RF-02). Es un modelo de dominio puro e
 * inmutable: no se persiste ni viaja por red en esta parte. Los días y los ejercicios se identifican
 * por su posición en la lista, que es también el orden en que el alumno los ve.
 */
data class BorradorRutina(
    val dias: List<BorradorDia> = emptyList(),
)

/**
 * Un día de la rutina, por ejemplo "Pecho y tríceps". El nombre es obligatorio en el dominio: si el
 * coach lo deja vacío, la UI pone "Día N" antes de validar (`docs/diseno/rutinas.md`).
 */
data class BorradorDia(
    val nombre: String,
    val ejercicios: List<BorradorEjercicio> = emptyList(),
)

/**
 * Un ejercicio del catálogo con sus parámetros objetivo. [cargaSugeridaKg] es opcional (`null` es
 * "sin sugerencia", nunca 0); [pideRir] indica si el alumno registra el RIR en cada serie.
 */
data class BorradorEjercicio(
    val ejercicio: Ejercicio,
    val series: Int,
    val repeticiones: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
) {
    companion object {
        /** El ejercicio recién agregado, con los valores iniciales de [LimitesRutina]. */
        fun nuevo(ejercicio: Ejercicio): BorradorEjercicio = BorradorEjercicio(
            ejercicio = ejercicio,
            series = LimitesRutina.SERIES_INICIAL,
            repeticiones = LimitesRutina.REPETICIONES_INICIAL,
            descansoSegundos = LimitesRutina.DESCANSO_SEGUNDOS_INICIAL,
            cargaSugeridaKg = null,
            pideRir = false,
        )
    }
}

/** Parámetro de un ejercicio que puede quedar fuera de rango. */
enum class CampoEjercicio {
    SERIES,
    REPETICIONES,
    DESCANSO,
    CARGA_SUGERIDA,
}

/**
 * Motivo por el que un borrador no se puede guardar. Cada error dice dónde está (índices desde 0),
 * para que la UI lo marque en el día o el ejercicio correspondiente.
 */
sealed interface ErrorDeBorrador {

    /** La cantidad de días está fuera de [LimitesRutina.DIAS] (incluye la rutina sin días). */
    data class CantidadDeDiasFueraDeRango(val cantidad: Int) : ErrorDeBorrador

    /** El nombre del día está en blanco. */
    data class DiaSinNombre(val dia: Int) : ErrorDeBorrador

    /** El nombre del día supera [LimitesRutina.NOMBRE_DIA_MAXIMO]. */
    data class NombreDeDiaDemasiadoLargo(val dia: Int) : ErrorDeBorrador

    /** El día no tiene ejercicios. */
    data class DiaSinEjercicios(val dia: Int) : ErrorDeBorrador

    /** Otro día anterior ya tiene el mismo nombre, sin distinguir mayúsculas. */
    data class NombreDeDiaRepetido(val dia: Int) : ErrorDeBorrador

    /** El día supera el máximo de [LimitesRutina.EJERCICIOS_POR_DIA]. */
    data class DemasiadosEjercicios(val dia: Int) : ErrorDeBorrador

    /** El mismo ejercicio del catálogo ya aparece antes en ese día. */
    data class EjercicioRepetido(val dia: Int, val ejercicio: Int) : ErrorDeBorrador

    /** Un parámetro del ejercicio está fuera de su rango en [LimitesRutina]. */
    data class ValorFueraDeRango(val dia: Int, val ejercicio: Int, val campo: CampoEjercicio) : ErrorDeBorrador
}

/**
 * Todos los errores del borrador, en orden de aparición. Una lista vacía significa que se puede
 * guardar (RF-02: no se guarda un día sin ejercicios ni con parámetros inválidos).
 */
fun BorradorRutina.validar(): List<ErrorDeBorrador> = buildList {
    if (dias.size !in LimitesRutina.DIAS) add(ErrorDeBorrador.CantidadDeDiasFueraDeRango(dias.size))
    val nombresVistos = mutableSetOf<String>()
    dias.forEachIndexed { indiceDia, dia ->
        val nombreLimpio = dia.nombre.trim()
        when {
            nombreLimpio.isEmpty() -> add(ErrorDeBorrador.DiaSinNombre(indiceDia))
            nombreLimpio.length > LimitesRutina.NOMBRE_DIA_MAXIMO -> add(ErrorDeBorrador.NombreDeDiaDemasiadoLargo(indiceDia))
            !nombresVistos.add(nombreLimpio.lowercase()) -> add(ErrorDeBorrador.NombreDeDiaRepetido(indiceDia))
        }
        addAll(dia.validarEjercicios(indiceDia))
    }
}

/** `true` si [validar] no encuentra errores. */
val BorradorRutina.esValido: Boolean get() = validar().isEmpty()

/**
 * `true` si [kg] es una carga sugerida válida: mayor a 0, hasta [LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG]
 * y con [LimitesRutina.CARGA_SUGERIDA_DECIMALES] decimales como máximo. NaN e infinito no lo son.
 * La UI lo puede usar para validar el campo mientras el coach tipea.
 */
fun esCargaSugeridaValida(kg: Double): Boolean {
    if (!(kg > 0.0 && kg <= LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG)) return false
    val escala = 10.0.pow(LimitesRutina.CARGA_SUGERIDA_DECIMALES)
    val escalado = kg * escala
    // Tolerancia por la representación binaria: 22.5 * 10 puede no dar exactamente 225.
    return abs(escalado - round(escalado)) < 1e-6
}

private fun BorradorDia.validarEjercicios(indiceDia: Int): List<ErrorDeBorrador> = buildList {
    when {
        ejercicios.isEmpty() -> add(ErrorDeBorrador.DiaSinEjercicios(indiceDia))
        ejercicios.size > LimitesRutina.EJERCICIOS_POR_DIA.last -> add(ErrorDeBorrador.DemasiadosEjercicios(indiceDia))
    }
    val idsVistos = mutableSetOf<String>()
    ejercicios.forEachIndexed { indiceEjercicio, ejercicio ->
        if (!idsVistos.add(ejercicio.ejercicio.id)) add(ErrorDeBorrador.EjercicioRepetido(indiceDia, indiceEjercicio))
        ejercicio.camposFueraDeRango().forEach { campo ->
            add(ErrorDeBorrador.ValorFueraDeRango(indiceDia, indiceEjercicio, campo))
        }
    }
}

private fun BorradorEjercicio.camposFueraDeRango(): List<CampoEjercicio> = buildList {
    if (series !in LimitesRutina.SERIES) add(CampoEjercicio.SERIES)
    if (repeticiones !in LimitesRutina.REPETICIONES) add(CampoEjercicio.REPETICIONES)
    if (descansoSegundos !in LimitesRutina.DESCANSO_SEGUNDOS) add(CampoEjercicio.DESCANSO)
    if (cargaSugeridaKg != null && !esCargaSugeridaValida(cargaSugeridaKg)) add(CampoEjercicio.CARGA_SUGERIDA)
}
