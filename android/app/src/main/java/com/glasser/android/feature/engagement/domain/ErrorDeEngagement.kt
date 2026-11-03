package com.glasser.android.feature.engagement.domain

/**
 * Fallos del engagement, ya traducidos para la UI. No llevan mensaje, causa ni valores: la UI elige el texto
 * según el tipo (regla 9). Un fallo nunca toca lo que hay en Room: la copia local sigue igual.
 */
sealed class ErrorDeEngagement : Exception() {

    /** No hay sesión del rol que pide la operación, o cambió (logout) mientras se esperaba la respuesta. */
    class SinSesion : ErrorDeEngagement()

    /** No se pudo contactar al servidor (o no hay red, para marcar una alerta vista). */
    class SinConexion : ErrorDeEngagement()

    /**
     * `404`: la cuenta del alumno ya no existe, o para el coach el alumno no está disponible (ajeno, pausado,
     * dado de baja o sin consentimiento) o la alerta no es de ese alumno.
     */
    class NoEncontrado : ErrorDeEngagement()

    /** `409` `CONSENTIMIENTO_REQUERIDO`: el alumno todavía no aceptó el consentimiento de datos de salud (D-146). */
    class SinConsentimiento : ErrorDeEngagement()

    /** Error del servidor o respuesta que no se pudo interpretar. */
    class Inesperado : ErrorDeEngagement()
}
