package com.glasser.android.feature.entrenamiento.domain

/**
 * Fallos del cronómetro de descanso. Ninguno toca la red. No llevan mensaje: la UI elige qué hacer
 * según el tipo. Cuando una operación falla no cambió nada.
 */
sealed class ErrorDeDescanso : Exception() {

    /** No hay sesión de alumno, o cambió (logout) mientras se escribía. */
    class SinSesion : ErrorDeDescanso()

    /**
     * La serie no es la última de la sesión en curso del alumno: no existe, es de otra cuenta, la
     * sesión ya terminó o después se registró otra.
     */
    class SerieNoEncontrada : ErrorDeDescanso()

    /** No hay un descanso en curso (se omitió, se registró la serie siguiente o se finalizó). */
    class SinDescanso : ErrorDeDescanso()

    /** Quedan 9:30 o más: "+30 s" pasaría el máximo de 10:00. */
    class NoSePuedeSumar : ErrorDeDescanso()
}
