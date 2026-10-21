package com.glasser.android.core.network.auth.dto

import kotlinx.serialization.Serializable

// DTOs del contrato de auth del backend (com.glasser.domain.auth.dto). Los que llevan una
// contraseña o un token redefinen toString para que nunca lleguen a un log (CLAUDE.md, regla 9).

/** `LoginRequest`. */
@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String,
) {
    override fun toString(): String = "LoginRequestDto(email=$email, password=<oculta>)"
}

/** `RefreshRequest`. */
@Serializable
data class RefreshRequestDto(
    val refreshToken: String,
) {
    override fun toString(): String = "RefreshRequestDto(refreshToken=<oculto>)"
}

/** `AuthResponse`: par de tokens y datos del usuario. */
@Serializable
data class AuthResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val tipo: String,
    val expiraEnSegundos: Long,
    val usuario: UsuarioDto,
) {
    override fun toString(): String =
        "AuthResponseDto(tipo=$tipo, expiraEnSegundos=$expiraEnSegundos, usuario=$usuario, tokens=<ocultos>)"
}

/**
 * `UsuarioResponse`. [rol] es `COACH` o `ALUMNO`; [coachId] es null si el usuario no es coach y
 * [alumnoId] es null si no es alumno.
 */
@Serializable
data class UsuarioDto(
    val id: String,
    val nombre: String,
    val email: String,
    val rol: String,
    val coachId: String? = null,
    val alumnoId: String? = null,
)
