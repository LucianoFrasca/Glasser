package com.glasser.android.feature.entrenamiento.domain

/**
 * Fallos de sincronizar la rutina del alumno, ya traducidos para la UI. No llevan mensaje, causa ni
 * código del backend: la UI elige el texto según el tipo y, mientras tanto, sigue mostrando la copia
 * local.
 */
sealed class ErrorDeRutinaAlumno : Exception() {

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDeRutinaAlumno()

    /** La cuenta del alumno no existe o está dada de baja (`404`, D-41). La copia local se borró. */
    class CuentaNoDisponible : ErrorDeRutinaAlumno()

    /** Error del servidor, respuesta que no se pudo interpretar o sesión que no es de alumno. */
    class Inesperado : ErrorDeRutinaAlumno()
}
