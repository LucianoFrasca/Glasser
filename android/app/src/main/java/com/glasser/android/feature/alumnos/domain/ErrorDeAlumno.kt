package com.glasser.android.feature.alumnos.domain

/**
 * Fallos de las operaciones de alumnos, ya traducidos para la UI. No llevan mensaje, causa ni código
 * del backend: la UI elige un texto genérico según el tipo. Se traducen por código HTTP, sin leer el
 * cuerpo, igual que en auth.
 */
sealed class ErrorDeAlumno : Exception() {

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDeAlumno()

    /** El alumno no existe o es de otro coach (el backend responde 404 en los dos casos). */
    class NoEncontrado : ErrorDeAlumno()

    /** Ya existe una cuenta con ese email. */
    class EmailEnUso : ErrorDeAlumno()

    /** Error del servidor o respuesta que no se pudo interpretar. */
    class Inesperado : ErrorDeAlumno()
}
