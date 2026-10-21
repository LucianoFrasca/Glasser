package com.glasser.android.feature.alumnos.data

import kotlinx.serialization.Serializable

// DTOs del contrato de alumnos del backend (com.glasser.domain.alumno.dto). Son la representación
// de red: distinta de la entidad de Room y del modelo de dominio. Los mappers están en
// [AlumnoMappers].

/**
 * `AlumnoResponse`. [consentimientoEn] y [creadoEn] llegan como texto ISO-8601 (Instant del backend)
 * y se serializan como String; el parseo a `Instant` se hace en el mapper, no acá, para que el DTO
 * no dependa de la precisión del serializador.
 */
@Serializable
data class AlumnoDto(
    val id: String,
    val nombre: String,
    val email: String,
    val estado: String,
    val restriccionesSalud: String? = null,
    val consentimientoEn: String? = null,
    val creadoEn: String,
)

/** `AltaAlumnoRequest`. El rol no viaja: el endpoint siempre crea un ALUMNO. */
@Serializable
data class AltaAlumnoRequestDto(
    val nombre: String,
    val email: String,
    val restriccionesSalud: String? = null,
)

/**
 * `AltaAlumnoResponse`. Trae la contraseña provisoria en claro una única vez; `toString` la oculta
 * para que nunca llegue a un log (CLAUDE.md, regla 9), igual que [LoginRequestDto].
 */
@Serializable
data class AltaAlumnoResponseDto(
    val id: String,
    val nombre: String,
    val email: String,
    val estado: String,
    val passwordProvisoria: String,
) {
    override fun toString(): String =
        "AltaAlumnoResponseDto(id=$id, nombre=$nombre, email=$email, estado=$estado, passwordProvisoria=<oculta>)"
}

/** `EditarAlumnoRequest`: solo las restricciones de salud son editables. Null o vacío las borra. */
@Serializable
data class EditarAlumnoRequestDto(
    val restriccionesSalud: String? = null,
)

/** `ConsentimientoRequest`: aceptación explícita, para no aceptar con un cuerpo vacío. */
@Serializable
data class ConsentimientoRequestDto(
    val acepto: Boolean,
)
