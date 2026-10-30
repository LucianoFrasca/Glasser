package com.glasser.android.feature.nutricion.domain

/**
 * Fallos de descargar el plan de alimentación del alumno, ya traducidos para la UI. No llevan mensaje,
 * causa ni código del backend: la UI elige el texto según el tipo y sigue mostrando la copia local.
 */
sealed class ErrorDePlanAlimentacion : Exception() {

    /** No se pudo contactar al servidor. */
    class SinConexion : ErrorDePlanAlimentacion()

    /** La cuenta del alumno no existe o está dada de baja (`404`, D-71). La copia local se borró. */
    class CuentaNoDisponible : ErrorDePlanAlimentacion()

    /** Error del servidor, respuesta que no se pudo interpretar o sesión que no es de alumno. */
    class Inesperado : ErrorDePlanAlimentacion()
}

/** Fallos de buscar alimentos en línea o por código de barras. Sin textos: la UI elige según el tipo. */
sealed class ErrorDeAlimento : Exception() {

    /** No hay red ahora: se avisa al instante, sin esperar un timeout (spec 0.3). Lo local sigue funcionando. */
    class SinConexion : ErrorDeAlimento()

    /** El código no tiene entre 8 y 14 dígitos. No se consultó nada. */
    class CodigoInvalido : ErrorDeAlimento()

    /** El texto pasa de 100 caracteres o la página está fuera de 0 a 1000. No se consultó nada. */
    class BusquedaInvalida : ErrorDeAlimento()

    /** El backend no conoce ese código de barras (`404`): se puede ofrecer la carga manual. */
    class NoEncontrado : ErrorDeAlimento()

    /** Error del servidor, respuesta ilegible o sesión que no es de alumno. No afirma que no exista. */
    class Inesperado : ErrorDeAlimento()
}
