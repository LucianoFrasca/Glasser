package com.glasser.android.feature.entrenamiento.domain

/**
 * Fallos de registrar un entrenamiento en el dispositivo. Ninguno toca la red: todo se escribe en Room
 * y lo envía la cola. No llevan mensaje ni valores: la UI elige el texto según el tipo. Cuando una
 * escritura falla no se guardó nada.
 */
sealed class ErrorDeEntrenamiento : Exception() {

    /** No hay sesión de alumno, o cambió (logout) mientras se escribía. */
    class SinSesion : ErrorDeEntrenamiento()

    /** El día no está en la rutina del alumno guardada en el celular. */
    class DiaNoEncontrado : ErrorDeEntrenamiento()

    /** Ya hay una sesión en curso: hay una sola por alumno. */
    class YaHayUnEntrenamientoEnCurso : ErrorDeEntrenamiento()

    /** La sesión no existe o es de otra cuenta. */
    class EntrenamientoNoEncontrado : ErrorDeEntrenamiento()

    /** La sesión ya terminó: no admite series nuevas (D-44). */
    class EntrenamientoFinalizado : ErrorDeEntrenamiento()

    /** El ejercicio no está en la copia del día de la sesión. */
    class EjercicioFueraDelDia : ErrorDeEntrenamiento()

    /** Peso fuera de 0 a 999,99 kg. */
    class PesoFueraDeRango : ErrorDeEntrenamiento()

    /** Repeticiones fuera de 1 a 100. */
    class RepeticionesFueraDeRango : ErrorDeEntrenamiento()

    /** RIR fuera de 0 a 5 (`null` sí vale: no es obligatorio). */
    class RirFueraDeRango : ErrorDeEntrenamiento()

    /** La sesión ya llegó a las 200 series. */
    class LimiteDeSeries : ErrorDeEntrenamiento()

    /**
     * La serie ya no se puede deshacer: pasó la ventana, ya se envió o se rechazó, la sesión terminó o
     * la serie no es de esta cuenta. No se borró nada.
     */
    class NoSePuedeDeshacer : ErrorDeEntrenamiento()

    /** El celular no pudo cifrar el registro para la cola (D-74). No se guardó nada en claro. */
    class NoSePudoGuardar : ErrorDeEntrenamiento()
}
