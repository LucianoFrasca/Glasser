package com.glasser.android.feature.rutinas.domain

/**
 * Fallos de la sincronización del catálogo, ya traducidos para la UI. No llevan mensaje ni código
 * del backend, igual que [com.glasser.android.feature.alumnos.domain.ErrorDeAlumno]. En los dos
 * casos la UI puede seguir mostrando la copia local.
 */
sealed class ErrorDeCatalogo : Exception() {

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDeCatalogo()

    /** Error del servidor o respuesta que no se pudo interpretar. */
    class Inesperado : ErrorDeCatalogo()
}
