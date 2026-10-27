package com.glasser.android.feature.auth.domain

/**
 * Usuario con sesión abierta. No lleva tokens: quedan encapsulados en la capa de datos.
 *
 * @property coachId id del coach si el usuario es [Rol.COACH]; `null` si es [Rol.ALUMNO].
 */
data class Sesion(
    val id: String,
    val nombre: String,
    val email: String,
    val rol: Rol,
    val coachId: String?,
) {

    /** "Tomás Medina" pasa a "Tomás". Un nombre vacío o en blanco no tiene primer nombre: `null`. */
    val primerNombre: String?
        get() = nombre.trim().substringBefore(' ').takeIf { it.isNotBlank() }
}

enum class Rol { COACH, ALUMNO }
