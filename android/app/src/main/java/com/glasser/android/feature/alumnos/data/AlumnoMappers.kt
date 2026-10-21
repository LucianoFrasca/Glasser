package com.glasser.android.feature.alumnos.data

import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import java.time.Instant

// Mappers explícitos entre las tres representaciones del alumno: DTO de red, entidad de Room y
// modelo de dominio. Ninguna se reutiliza como otra.

/** DTO de red a entidad de Room. [coachId] no viene en el DTO: lo pone el repositorio desde la sesión. */
fun AlumnoDto.toEntity(coachId: String): AlumnoEntity = AlumnoEntity(
    id = id,
    coachId = coachId,
    nombre = nombre,
    email = email,
    estado = estado,
    restriccionesSalud = restriccionesSalud,
    consentimientoEnMillis = consentimientoEn?.let { Instant.parse(it).toEpochMilli() },
    creadoEnMillis = Instant.parse(creadoEn).toEpochMilli(),
)

/**
 * Respuesta del alta a entidad de Room. El alta no trae fechas: el alumno está recién creado, sin
 * consentimiento, con [creadoEn] aproximado por el reloj del dispositivo hasta la próxima sync.
 */
fun AltaAlumnoResponseDto.toEntityRecienCreado(coachId: String, creadoEn: Instant): AlumnoEntity =
    AlumnoEntity(
        id = id,
        coachId = coachId,
        nombre = nombre,
        email = email,
        estado = estado,
        restriccionesSalud = null,
        consentimientoEnMillis = null,
        creadoEnMillis = creadoEn.toEpochMilli(),
    )

/** Entidad de Room a modelo de dominio. Un estado desconocido se trata como [EstadoAlumno.INVITADO]. */
fun AlumnoEntity.toDomain(): Alumno = Alumno(
    id = id,
    nombre = nombre,
    email = email,
    estado = estado.toEstadoAlumno(),
    restriccionesSalud = restriccionesSalud,
    consentimientoEn = consentimientoEnMillis?.let(Instant::ofEpochMilli),
    creadoEn = Instant.ofEpochMilli(creadoEnMillis),
)

private fun String.toEstadoAlumno(): EstadoAlumno =
    EstadoAlumno.entries.firstOrNull { it.name == this } ?: EstadoAlumno.INVITADO
