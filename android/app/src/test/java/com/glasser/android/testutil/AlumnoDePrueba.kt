package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.AltaAlumnoResponseDto
import com.glasser.android.feature.alumnos.data.AlumnoDto

const val ID_ALUMNO = "11111111-2222-4333-8444-555555555555"

fun alumnoDto(
    id: String = ID_ALUMNO,
    nombre: String = "Juan Pérez",
    email: String = "juan@ejemplo.com",
    estado: String = "ACTIVO",
    restriccionesSalud: String? = null,
    consentimientoEn: String? = null,
    creadoEn: String = "2026-01-15T10:30:00Z",
) = AlumnoDto(
    id = id,
    nombre = nombre,
    email = email,
    estado = estado,
    restriccionesSalud = restriccionesSalud,
    consentimientoEn = consentimientoEn,
    creadoEn = creadoEn,
)

fun altaAlumnoResponseDto(
    id: String = ID_ALUMNO,
    nombre: String = "Juan Pérez",
    email: String = "juan@ejemplo.com",
    estado: String = "INVITADO",
    passwordProvisoria: String = "Provisoria123",
) = AltaAlumnoResponseDto(
    id = id,
    nombre = nombre,
    email = email,
    estado = estado,
    passwordProvisoria = passwordProvisoria,
)
