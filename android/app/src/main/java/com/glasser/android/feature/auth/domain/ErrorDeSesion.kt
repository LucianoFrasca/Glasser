package com.glasser.android.feature.auth.domain

/**
 * Fallos de las operaciones de sesión, ya traducidos para la UI. No llevan mensaje, causa ni
 * código del backend: la UI elige un texto genérico según el tipo (RNF-13).
 */
sealed class ErrorDeSesion : Exception() {

    /** Email o contraseña incorrectos (o con formato inválido). */
    class CredencialesInvalidas : ErrorDeSesion()

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDeSesion()

    /** La sesión ya no es válida y se cerró: hay que volver a iniciar sesión. */
    class SesionVencida : ErrorDeSesion()

    /** Error del servidor o respuesta que no se pudo interpretar. */
    class Inesperado : ErrorDeSesion()
}
