package com.glasser.android.feature.nutricion.domain

/**
 * Fallos de registrar o deshacer una comida en el dispositivo. Ninguno toca la red: todo se escribe en
 * Room y lo envía la cola. No llevan mensaje ni valores: la UI elige el texto según el tipo. Cuando una
 * escritura falla no se guardó nada.
 */
sealed class ErrorDeRegistroComida : Exception() {

    /** No hay sesión de alumno, o cambió (logout) mientras se escribía. */
    class SinSesion : ErrorDeRegistroComida()

    /** La comida no está en el plan guardado en el celular (o es de otra cuenta). */
    class ComidaNoEncontrada : ErrorDeRegistroComida()

    /** La fecha está a más de 90 días atrás o a más de 1 día adelante de hoy. */
    class FechaFueraDeRango : ErrorDeRegistroComida()

    /** La fecha no cae en el día de la semana de la comida. */
    class FechaNoCorrespondeALaComida : ErrorDeRegistroComida()

    /** Esa comida ya está registrada en esa fecha: hay una sola por comida y día (RF-03). */
    class ComidaYaRegistrada : ErrorDeRegistroComida()

    /** La fecha ya tiene 16 registros, el tope del backend. */
    class LimiteDeRegistros : ErrorDeRegistroComida()

    /** Mandó alimentos o descripción en una modalidad que no los lleva. */
    class ContenidoNoCorrespondeALaModalidad : ErrorDeRegistroComida()

    /** Comida LIBRE sin descripción (o solo con espacios). */
    class DescripcionVacia : ErrorDeRegistroComida()

    /** Descripción de más de 300 caracteres. */
    class DescripcionMuyLarga : ErrorDeRegistroComida()

    /** Descripción con caracteres de control o de formato. */
    class DescripcionConCaracteresNoPermitidos : ErrorDeRegistroComida()

    /** EDITADO o REEMPLAZADO sin alimentos. */
    class SinAlimentos : ErrorDeRegistroComida()

    /** Más de 20 alimentos. */
    class DemasiadosAlimentos : ErrorDeRegistroComida()

    /** El mismo alimento dos veces. */
    class AlimentoRepetido : ErrorDeRegistroComida()

    /** Cantidad fuera de 0,01 a 9999,99 porciones. */
    class CantidadFueraDeRango : ErrorDeRegistroComida()

    /** EDITADO con un alimento que no es de la comida: es un REEMPLAZADO. */
    class EditadoConAlimentosFueraDeLaComida : ErrorDeRegistroComida()

    /** EDITADO idéntico a la comida del plan: es un PLAN_COMPLETO. */
    class EditadoSinCambios : ErrorDeRegistroComida()

    /** REEMPLAZADO solo con alimentos de la comida: es un EDITADO o un PLAN_COMPLETO. */
    class ReemplazadoSinAlimentosNuevos : ErrorDeRegistroComida()

    /**
     * Un alimento o su porción no están guardados en el celular (no salieron de una búsqueda ni de un
     * escaneo), así que no se pueden calcular sus macros.
     */
    class AlimentoNoDisponible : ErrorDeRegistroComida()

    /**
     * El registro ya no se puede deshacer: pasó la ventana, ya se envió o se rechazó, o no es de esta
     * cuenta. No se borró nada.
     */
    class NoSePuedeDeshacer : ErrorDeRegistroComida()

    /** El celular no pudo cifrar el registro para la cola (D-74). No se guardó nada en claro. */
    class NoSePudoGuardar : ErrorDeRegistroComida()
}
