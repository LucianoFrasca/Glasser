package com.glasser.android.feature.auth.ui

/**
 * Error general del formulario (banner, no del campo). No lleva texto: lo elige la UI según el
 * tipo, para no acoplar el `ViewModel` a `strings.xml` (RNF-13: el mensaje de credenciales nunca
 * distingue cuál dato está mal).
 */
enum class LoginError {
    /** 401: email o contraseña incorrectos. */
    Credenciales,

    /** No se pudo contactar al servidor. */
    Red,

    /** Error del servidor, o cualquier otra falla inesperada. */
    Servidor,
}

/**
 * Estado inmutable de [LoginScreen]. Ver `docs/diseno/auth.md` para los estados y el copy.
 */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val emailFormatoInvalido: Boolean = false,
    val error: LoginError? = null,
) {
    /** Habilita "ingresar": campos completos, email con formato válido y sin una request en curso. */
    val puedeEnviar: Boolean
        get() = !loading && email.isNotBlank() && password.isNotBlank() && !emailFormatoInvalido
}

/** Validación de formato local, sin tocar la red (regla RNF-13: nunca se le pide nada al servidor con un formato inválido). */
internal fun esFormatoDeEmailValido(email: String): Boolean {
    if (email.isBlank()) return true // campo vacío: no se marca error de formato, solo deshabilita el botón
    val arroba = email.indexOf('@')
    if (arroba <= 0 || arroba == email.length - 1) return false
    val dominio = email.substring(arroba + 1)
    return dominio.contains('.') && !dominio.startsWith('.') && !dominio.endsWith('.')
}
