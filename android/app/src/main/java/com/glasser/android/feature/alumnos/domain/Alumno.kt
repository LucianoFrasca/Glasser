package com.glasser.android.feature.alumnos.domain

import java.time.Instant

/** Estado del alumno, en el ciclo que maneja el backend. */
enum class EstadoAlumno {
    INVITADO,
    ACTIVO,
    PAUSADO,
    BAJA,
}

/**
 * Alumno como lo ve la capa de UI. Es Kotlin puro: sin anotaciones de Room ni de serialización. Las
 * fechas son `Instant` para no perder precisión respecto del `Instant` del backend.
 *
 * [consentimientoEn] es `null` mientras el alumno no haya aceptado el consentimiento de datos de
 * salud.
 */
data class Alumno(
    val id: String,
    val nombre: String,
    val email: String,
    val estado: EstadoAlumno,
    val restriccionesSalud: String?,
    val consentimientoEn: Instant?,
    val creadoEn: Instant,
)
