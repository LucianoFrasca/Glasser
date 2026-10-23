package com.glasser.android.feature.rutinas.domain

import java.time.Instant

/**
 * Versión vigente de la rutina de un alumno (D-38). Es de solo lectura: cada guardado crea una
 * versión nueva con ids nuevos de días y ejercicios. [version] es 1 la primera vez y suma 1 por
 * cada guardado; [fechaInicio] es cuando empezó a regir. Días y ejercicios vienen en el orden en
 * que se ejecutan.
 */
data class Rutina(
    val version: Int,
    val fechaInicio: Instant,
    val dias: List<DiaDeRutina>,
)

/** Un día de la versión vigente. [id] es estable dentro de esta versión. */
data class DiaDeRutina(
    val id: String,
    val nombre: String,
    val ejercicios: List<EjercicioDeRutina>,
)

/**
 * Ejercicio planificado de un día. [id] es estable dentro de la versión y es el que van a referenciar
 * las series del entrenamiento (D-37). [ejercicioId] es el ejercicio del catálogo; [nombre] y
 * [grupoMuscular] son los que informa el backend para esta versión. Los parámetros siguen D-39:
 * [cargaSugeridaKg] y [nota] son `null` cuando el coach no los cargó.
 */
data class EjercicioDeRutina(
    val id: String,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
    val nota: String?,
)

/**
 * La versión vigente como borrador, para precargar el constructor y editarla. El borrador necesita
 * el [Ejercicio] completo del catálogo (con el id de su grupo muscular), que la respuesta del backend
 * no trae: se toma de [catalogo], indexado por id (por ejemplo, la copia local de
 * [EjercicioRepository]). Devuelve `null` si algún ejercicio de la rutina no está en [catalogo]
 * (catálogo local todavía sin sincronizar): la UI tiene que sincronizarlo y volver a intentar.
 */
fun Rutina.aBorrador(catalogo: Map<String, Ejercicio>): BorradorRutina? {
    val dias = dias.map { dia ->
        val ejercicios = dia.ejercicios.map { planificado ->
            val ejercicio = catalogo[planificado.ejercicioId] ?: return null
            BorradorEjercicio(
                ejercicio = ejercicio,
                series = planificado.series,
                repeticionesMin = planificado.repeticionesMin,
                repeticionesMax = planificado.repeticionesMax,
                descansoSegundos = planificado.descansoSegundos,
                cargaSugeridaKg = planificado.cargaSugeridaKg,
                pideRir = planificado.pideRir,
                nota = planificado.nota,
            )
        }
        BorradorDia(nombre = dia.nombre, ejercicios = ejercicios)
    }
    return BorradorRutina(dias)
}
