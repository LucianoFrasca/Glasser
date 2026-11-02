package com.glasser.android.feature.progreso.domain

/**
 * Fallos del progreso, ya traducidos para la UI. No llevan mensaje, causa, valores ni rutas: la UI elige el
 * texto según el tipo (regla 9). Cuando una escritura falla no se guardó nada.
 */
sealed class ErrorDeProgreso : Exception() {

    /** No hay sesión de alumno, o cambió (logout) mientras se escribía. */
    class SinSesion : ErrorDeProgreso()

    /** El peso no está entre 20 y 500 kg. */
    class PesoFueraDeRango : ErrorDeProgreso()

    /** El peso tiene más de un decimal (72,55): nunca se redondea en silencio (D-114). */
    class PesoConDemasiadosDecimales : ErrorDeProgreso()

    /**
     * La fecha no se puede usar: un peso solo puede ser de hoy hasta 7 días atrás (D-115) y una foto, de hoy
     * hacia atrás y desde 2020.
     */
    class FechaFueraDeRango : ErrorDeProgreso()

    /** La foto no viene de un proveedor de contenido (`content://`): no se lee (D-137). */
    class OrigenNoPermitido : ErrorDeProgreso()

    /** El archivo elegido no se puede leer como imagen. */
    class ImagenIlegible : ErrorDeProgreso()

    /** La foto sigue pasando de 5 MB después de comprimirla. */
    class FotoDemasiadoGrande : ErrorDeProgreso()

    /** El alumno ya tiene 100 fotos, el tope del backend (D-116). */
    class LimiteDeFotos : ErrorDeProgreso()

    /** El celular no pudo cifrar la fila de la cola (D-74) o escribir el archivo. No se guardó nada. */
    class NoSePudoGuardar : ErrorDeProgreso()

    /**
     * El alumno todavía no aceptó el consentimiento de datos de salud: el backend responde `409` `CONSENTIMIENTO_REQUERIDO` (D-146).
     * Lo local sigue igual; la UI manda a la pantalla de consentimiento.
     */
    class SinConsentimiento : ErrorDeProgreso()

    /** Hace falta red y no hay: se avisa al instante, sin esperar un timeout. Lo local sigue igual. */
    class SinConexion : ErrorDeProgreso()

    /** El peso o la foto no están (en el celular o en el backend). */
    class NoEncontrado : ErrorDeProgreso()

    /** Error del servidor o respuesta que no se pudo interpretar. Lo local sigue igual. */
    class Inesperado : ErrorDeProgreso()
}
