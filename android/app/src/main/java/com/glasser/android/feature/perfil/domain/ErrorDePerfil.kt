package com.glasser.android.feature.perfil.domain

/**
 * Fallos de exportar los datos y de eliminar la cuenta (RNF-29), ya traducidos para la UI. No llevan mensaje,
 * causa ni código del backend: la UI elige un texto genérico según el tipo. Con cualquiera de ellos no se borró
 * nada local ni se cerró la sesión por la operación, y se puede reintentar.
 */
sealed class ErrorDePerfil : Exception() {

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDePerfil()

    /** Error del servidor, una respuesta inesperada o se pasó el tope de tiempo. */
    class Servidor : ErrorDePerfil()

    /**
     * La sesión ya no es válida: el backend respondió 401 y el refresh automático no pudo renovarla. Esa sesión la
     * cierra el refresh rechazado, como en el resto de la app; esta operación no borra nada por su cuenta.
     */
    class SesionInvalida : ErrorDePerfil()
}
