package com.glasser.android.feature.rutinas.domain

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * Rutina que el coach está armando y todavía no guardó (RF-02). Es un modelo de dominio puro e
 * inmutable: se guarda con [RutinaRepository.guardar], que la manda completa y crea una versión
 * nueva (D-38). Los días y los ejercicios se identifican por su posición en la lista, que es también
 * el orden en que el alumno los ve.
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
 * Un ejercicio del catálogo con sus parámetros objetivo (D-39). Las repeticiones son un rango
 * ([repeticionesMin] a [repeticionesMax]); un número fijo se carga con los dos iguales.
 * [cargaSugeridaKg] es opcional: `null` es "sin sugerencia" y 0 es una carga de 0 kg. [pideRir]
 * indica si el alumno registra el RIR en cada serie. [nota] es opcional; se guarda sin los espacios
 * de los extremos y en blanco queda `null` ([notaNormalizada]).
 */
data class BorradorEjercicio(
    val ejercicio: Ejercicio,
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
    val nota: String? = null,
) {
    companion object {
        /** El ejercicio recién agregado, con los valores iniciales de [LimitesRutina]. */
        fun nuevo(ejercicio: Ejercicio): BorradorEjercicio = BorradorEjercicio(
            ejercicio = ejercicio,
            series = LimitesRutina.SERIES_INICIAL,
            repeticionesMin = LimitesRutina.REPETICIONES_INICIAL,
            repeticionesMax = LimitesRutina.REPETICIONES_INICIAL,
            descansoSegundos = LimitesRutina.DESCANSO_SEGUNDOS_INICIAL,
            cargaSugeridaKg = null,
            pideRir = false,
            nota = null,
        )
    }
}

/**
 * Parámetro de un ejercicio. Lo usan [ErrorDeBorrador.ValorFueraDeRango] y los detalles de un `400`
 * del backend ([DetalleDeValidacion]) para marcar el campo.
 */
enum class CampoEjercicio {
    SERIES,
    REPETICIONES_MIN,
    REPETICIONES_MAX,
    DESCANSO,
    CARGA_SUGERIDA,
    NOTA,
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

    /** El nombre del día tiene caracteres de control (tabulación, NUL, etc.). */
    data class NombreDeDiaConCaracteresNoPermitidos(val dia: Int) : ErrorDeBorrador

    /** Otro día anterior ya tiene el mismo nombre, sin distinguir mayúsculas. */
    data class NombreDeDiaRepetido(val dia: Int) : ErrorDeBorrador

    /** El día no tiene ejercicios. */
    data class DiaSinEjercicios(val dia: Int) : ErrorDeBorrador

    /** El día supera el máximo de [LimitesRutina.EJERCICIOS_POR_DIA]. */
    data class DemasiadosEjercicios(val dia: Int) : ErrorDeBorrador

    /** El mismo ejercicio del catálogo ya aparece antes en ese día. */
    data class EjercicioRepetido(val dia: Int, val ejercicio: Int) : ErrorDeBorrador

    /** Un parámetro del ejercicio está fuera de su rango en [LimitesRutina]. */
    data class ValorFueraDeRango(val dia: Int, val ejercicio: Int, val campo: CampoEjercicio) : ErrorDeBorrador

    /** Las repeticiones mínimas superan a las máximas. */
    data class RepeticionesMinimasMayoresQueMaximas(val dia: Int, val ejercicio: Int) : ErrorDeBorrador

    /** La nota supera [LimitesRutina.NOTA_MAXIMO]. */
    data class NotaDemasiadoLarga(val dia: Int, val ejercicio: Int) : ErrorDeBorrador

    /** La nota tiene caracteres de control distintos del salto de línea. */
    data class NotaConCaracteresNoPermitidos(val dia: Int, val ejercicio: Int) : ErrorDeBorrador
}

/**
 * Todos los errores del borrador, en orden de aparición. Una lista vacía significa que se puede
 * guardar (RF-02: no se guarda un día sin ejercicios ni con parámetros inválidos). Son las mismas
 * reglas que aplica el backend (D-39), más la de no repetir un ejercicio en el mismo día
 * (`docs/diseno/rutinas.md` §0.5), que el backend no exige.
 */
fun BorradorRutina.validar(): List<ErrorDeBorrador> = buildList {
    if (dias.size !in LimitesRutina.DIAS) add(ErrorDeBorrador.CantidadDeDiasFueraDeRango(dias.size))
    val nombresVistos = mutableSetOf<String>()
    dias.forEachIndexed { indiceDia, dia ->
        val nombreLimpio = dia.nombre.trim()
        when {
            nombreLimpio.isEmpty() -> add(ErrorDeBorrador.DiaSinNombre(indiceDia))
            nombreLimpio.length > LimitesRutina.NOMBRE_DIA_MAXIMO -> add(ErrorDeBorrador.NombreDeDiaDemasiadoLargo(indiceDia))
            nombreLimpio.any(::esCaracterDeControl) -> add(ErrorDeBorrador.NombreDeDiaConCaracteresNoPermitidos(indiceDia))
            !nombresVistos.add(nombreLimpio.lowercase()) -> add(ErrorDeBorrador.NombreDeDiaRepetido(indiceDia))
        }
        addAll(dia.validarEjercicios(indiceDia))
    }
}

/** `true` si [validar] no encuentra errores. */
val BorradorRutina.esValido: Boolean get() = validar().isEmpty()

/**
 * `true` si [kg] es una carga sugerida válida: de 0 a [LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG] y
 * con [LimitesRutina.CARGA_SUGERIDA_DECIMALES] decimales como máximo. NaN e infinito no lo son. La
 * UI lo puede usar para validar el campo mientras el coach tipea.
 */
fun esCargaSugeridaValida(kg: Double): Boolean {
    if (!(kg >= 0.0 && kg <= LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG)) return false
    val escala = 10.0.pow(LimitesRutina.CARGA_SUGERIDA_DECIMALES)
    val escalado = kg * escala
    // Tolerancia por la representación binaria: 22.25 * 100 puede no dar exactamente 2225.
    return abs(escalado - round(escalado)) < 1e-6
}

/** La nota como se guarda (D-39): sin los espacios de los extremos, y `null` si queda en blanco. */
fun notaNormalizada(nota: String?): String? = nota?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Caracteres de control, la misma clase `\p{Cntrl}` que rechaza el backend: de U+0000 a U+001F y
 * U+007F.
 */
private fun esCaracterDeControl(c: Char): Boolean = c.code < 0x20 || c.code == 0x7F

/** La nota admite saltos de línea; el resto de los caracteres de control no. */
private fun esCaracterNoPermitidoEnNota(c: Char): Boolean = esCaracterDeControl(c) && c != '\n' && c != '\r'

private fun BorradorDia.validarEjercicios(indiceDia: Int): List<ErrorDeBorrador> = buildList {
    when {
        ejercicios.isEmpty() -> add(ErrorDeBorrador.DiaSinEjercicios(indiceDia))
        ejercicios.size > LimitesRutina.EJERCICIOS_POR_DIA.last -> add(ErrorDeBorrador.DemasiadosEjercicios(indiceDia))
    }
    val idsVistos = mutableSetOf<String>()
    ejercicios.forEachIndexed { indiceEjercicio, ejercicio ->
        if (!idsVistos.add(ejercicio.ejercicio.id)) add(ErrorDeBorrador.EjercicioRepetido(indiceDia, indiceEjercicio))
        addAll(ejercicio.validar(indiceDia, indiceEjercicio))
    }
}

private fun BorradorEjercicio.validar(dia: Int, ejercicio: Int): List<ErrorDeBorrador> = buildList {
    fun fueraDeRango(campo: CampoEjercicio) = add(ErrorDeBorrador.ValorFueraDeRango(dia, ejercicio, campo))

    if (series !in LimitesRutina.SERIES) fueraDeRango(CampoEjercicio.SERIES)
    val minimoEnRango = repeticionesMin in LimitesRutina.REPETICIONES
    val maximoEnRango = repeticionesMax in LimitesRutina.REPETICIONES
    if (!minimoEnRango) fueraDeRango(CampoEjercicio.REPETICIONES_MIN)
    if (!maximoEnRango) fueraDeRango(CampoEjercicio.REPETICIONES_MAX)
    if (minimoEnRango && maximoEnRango && repeticionesMin > repeticionesMax) {
        add(ErrorDeBorrador.RepeticionesMinimasMayoresQueMaximas(dia, ejercicio))
    }
    if (descansoSegundos !in LimitesRutina.DESCANSO_SEGUNDOS) fueraDeRango(CampoEjercicio.DESCANSO)
    if (cargaSugeridaKg != null && !esCargaSugeridaValida(cargaSugeridaKg)) fueraDeRango(CampoEjercicio.CARGA_SUGERIDA)
    val notaLimpia = notaNormalizada(nota)
    if (notaLimpia != null) {
        if (notaLimpia.length > LimitesRutina.NOTA_MAXIMO) add(ErrorDeBorrador.NotaDemasiadoLarga(dia, ejercicio))
        if (notaLimpia.any(::esCaracterNoPermitidoEnNota)) add(ErrorDeBorrador.NotaConCaracteresNoPermitidos(dia, ejercicio))
    }
}
