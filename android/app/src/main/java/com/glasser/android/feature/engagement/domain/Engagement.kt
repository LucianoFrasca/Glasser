package com.glasser.android.feature.engagement.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/*
 * Modelos de dominio del engagement (parte 15): racha del alumno, tablero y alertas del coach y resumen semanal.
 * Son copias de lo que calcula el backend (D-157 a D-163): la app no calcula nada de esto. Los decimales van en
 * centésimas (`Long`), nunca en `Double`, como el resto del proyecto. `actualizadoEn` es cuándo se bajó la copia
 * local (engagement.md 0.4).
 */

/**
 * Racha del alumno de la sesión (D-157). [ultimaActividad] es `null` si nunca registró un entrenamiento ni una
 * comida. [diasActivosEstaSemana] es un conteo, no los días (de lunes a hoy, en la zona del alumno).
 */
data class Racha(
    val actual: Int,
    val maxima: Int,
    val ultimaActividad: LocalDate?,
    val enRiesgoHoy: Boolean,
    val diasActivosEstaSemana: Int,
    val actualizadaEn: Instant,
)

/** Motivo de una alerta (D-158, D-160). */
enum class TipoDeAlerta { INACTIVIDAD, SIN_ENTRENAR, RACHA_PERDIDA }

/** Una alerta está ABIERTA hasta que el coach la marca vista (D-161). */
enum class EstadoDeAlerta { ABIERTA, VISTA }

/**
 * Alerta de un alumno para su coach. [semanaInicio] es el lunes de la semana de la alerta; [valor] son los días
 * sin actividad (`INACTIVIDAD`) o de la racha cortada (`RACHA_PERDIDA`), y `null` en `SIN_ENTRENAR`. No lleva
 * datos de salud.
 */
data class Alerta(
    val id: String,
    val alumnoId: String,
    val tipo: TipoDeAlerta,
    val estado: EstadoDeAlerta,
    val semanaInicio: LocalDate,
    val creadaEn: Instant,
    val vistaEn: Instant?,
    val valor: Int?,
)

/**
 * Una fila del tablero (D-159). [adherenciaCentesimas] va de 0 a 100 (`67` = 0,67) y es `null` sin plan o sin
 * comidas asignadas en la semana; [ultimaActividad] es `null` si nunca hubo. Sin peso ni datos de salud.
 */
data class AlumnoEnTablero(
    val alumnoId: String,
    val nombre: String,
    val entrenamientosSemana: Int,
    val adherenciaCentesimas: Long?,
    val rachaActual: Int,
    val ultimaActividad: LocalDate?,
    val inactivo: Boolean,
    val alertasAbiertas: List<Alerta>,
)

/** El tablero del coach tal como vino la última vez, en el orden de la API (por nombre). */
data class Tablero(
    val alumnos: List<AlumnoEnTablero>,
    val actualizadoEn: Instant,
)

/** Las últimas alertas de un alumno (como mucho 100, de la más nueva a la más vieja), abiertas y vistas. */
data class AlertasDeAlumno(
    val alertas: List<Alerta>,
    val actualizadasEn: Instant,
)

/**
 * Resumen de una semana cerrada (D-163), de lunes [semanaInicio] a domingo [semanaFin]. [volumenCentesimasKg] y
 * [variacionPesoCentesimasKg] van en centésimas de kg; [adherenciaCentesimas], de 0 a 100. La variación de peso
 * es `null` si falta el peso de la semana o uno anterior, o sin consentimiento; el backend la recalcula en cada
 * lectura. [calculadoEn] es cuándo el backend armó la foto y [actualizadoEn], cuándo se bajó.
 */
data class ResumenSemanal(
    val alumnoId: String,
    val semanaInicio: LocalDate,
    val semanaFin: LocalDate,
    val entrenamientos: Int,
    val series: Int,
    val volumenCentesimasKg: Long,
    val comidasRegistradas: Int,
    val comidasAsignadas: Int,
    val adherenciaCentesimas: Long?,
    val rachaAlCierre: Int,
    val variacionPesoCentesimasKg: Long?,
    val calculadoEn: Instant,
    val actualizadoEn: Instant,
)

/** Cómo terminó un pedido de resumen semanal que llegó al backend. */
sealed interface DescargaDeResumen {

    /** El resumen de [semanaInicio] quedó en Room. */
    data class Disponible(val semanaInicio: LocalDate) : DescargaDeResumen

    /**
     * El backend respondió `204`: la semana está en curso, es anterior al consentimiento o tiene más de 12
     * semanas (o no hay ninguna cerrada). No es un error y no se guarda nada.
     */
    data object SinResumen : DescargaDeResumen
}

/** El lunes de la semana de [fecha] (la semana empieza el lunes, D-156). */
fun lunesDe(fecha: LocalDate): LocalDate = fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/**
 * El lunes de la última semana cerrada vista desde [hoy]: la anterior a la que está en curso. Sirve para leer de
 * Room la semana que el backend devuelve sin `semana`, antes de que responda (o sin red).
 */
fun ultimaSemanaCerrada(hoy: LocalDate): LocalDate = lunesDe(hoy).minusWeeks(1)
