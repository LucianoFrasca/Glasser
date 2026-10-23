package com.glasser.android.feature.rutinas.domain

/**
 * Fallos de leer o guardar la rutina de un alumno, ya traducidos para la UI. Solo
 * [Validacion] lleva texto del backend: es el mensaje en español que el backend escribe para el
 * usuario (D-47); el resto la UI lo elige según el tipo.
 */
sealed class ErrorDeRutina : Exception() {

    /** No se pudo contactar al servidor. Si fue un guardado, no se sabe si llegó. */
    class SinConexion : ErrorDeRutina()

    /** El alumno no existe, es de otro coach o está dado de baja (`404`, D-41). */
    class AlumnoNoEncontrado : ErrorDeRutina()

    /** Otro guardado de la misma rutina se procesó al mismo tiempo (`409`, D-38). Se puede reintentar. */
    class ConflictoDeConcurrencia : ErrorDeRutina()

    /**
     * El backend rechazó la rutina (`400` `VALIDACION`). [mensaje] es el texto general para mostrar;
     * [detalles] señala, cuando el backend lo informa, el día y el ejercicio de cada problema.
     */
    class Validacion(
        val mensaje: String,
        val detalles: List<DetalleDeValidacion>,
    ) : ErrorDeRutina()

    /** Error del servidor, respuesta que no se pudo interpretar o sesión sin coach. */
    class Inesperado : ErrorDeRutina()
}

/**
 * Un problema puntual de un `400`. [dia] y [ejercicio] son índices desde 0 en las listas del
 * borrador (`null` si el problema no es de un día o de un ejercicio); [campo] es el parámetro del
 * ejercicio cuando se puede identificar. [mensaje] viene del backend, en español.
 */
data class DetalleDeValidacion(
    val dia: Int?,
    val ejercicio: Int?,
    val campo: CampoEjercicio?,
    val mensaje: String,
)
