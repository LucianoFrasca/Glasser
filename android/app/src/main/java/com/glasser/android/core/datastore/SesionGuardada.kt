package com.glasser.android.core.datastore

import kotlinx.serialization.Serializable

/**
 * Sesión tal como se persiste (cifrada) en [SessionDataStore]. Es la representación local:
 * no es el DTO de la API ni el modelo de dominio.
 *
 * `toString` no incluye los tokens, para que nunca terminen en un log (CLAUDE.md, regla 9).
 */
@Serializable
data class SesionGuardada(
    val accessToken: String,
    val refreshToken: String,
    val usuario: UsuarioGuardado,
) {
    override fun toString(): String = "SesionGuardada(usuario=$usuario, tokens=<ocultos>)"
}

@Serializable
data class UsuarioGuardado(
    val id: String,
    val nombre: String,
    val email: String,
    val rol: String,
    val coachId: String? = null,
    // Default null para no romper las sesiones guardadas antes de este campo.
    val alumnoId: String? = null,
)
