package com.glasser.android.feature.perfil.ui

import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import java.io.File

/**
 * Estado de Perfil. Perfil es estático y no depende de la red: no tiene cargando ni vacío propios (docs/diseno/perfil.md 6.1).
 *
 * @property nombre nombre del alumno de la sesión guardada en el celular; `null` si todavía no llegó.
 * @property email email del alumno, `null` si todavía no llegó.
 * @property exportacion en qué está "Exportar mis datos".
 * @property envio lo que el alumno guardó y todavía no llegó al servidor: lo que avisan los diálogos de cerrar sesión
 * (se conserva) y de eliminar la cuenta (se pierde), y la nota de la fila de exportar.
 * @property hayEntrenamientoEnCurso hay una sesión de entrenamiento sin terminar: la menciona el cierre de sesión.
 * @property cierre el cierre de sesión: el diálogo abierto o ya pedido.
 * @property eliminacion el diálogo de "¿Eliminar tu cuenta?".
 */
data class PerfilUiState(
    val nombre: String? = null,
    val email: String? = null,
    val exportacion: EstadoDeExportacion = EstadoDeExportacion.Reposo,
    val envio: EstadoDeEnvio = EstadoDeEnvio.TODO_ENVIADO,
    val hayEntrenamientoEnCurso: Boolean = false,
    val cierre: EstadoDeCierre = EstadoDeCierre.NoPedido,
    val eliminacion: EstadoDeEliminacion = EstadoDeEliminacion.Cerrada,
) {

    /** Mientras se prepara la exportación o se cierra la sesión, las tres filas no se pueden volver a tocar. */
    val filasHabilitadas: Boolean
        get() = exportacion != EstadoDeExportacion.Preparando && cierre != EstadoDeCierre.Cerrando
}

/** Exportar es una operación en línea: sin conexión ni se intenta. */
sealed interface EstadoDeExportacion {
    data object Reposo : EstadoDeExportacion

    data object Preparando : EstadoDeExportacion

    /** Falló la descarga o no hubo con qué compartir el archivo. */
    data object ConError : EstadoDeExportacion

    /** No había conexión al tocar: no se hizo el pedido. */
    data object SinConexion : EstadoDeExportacion
}

sealed interface EstadoDeCierre {
    data object NoPedido : EstadoDeCierre

    /** @property sinConexion no había conexión en el momento de abrir el diálogo: decide el párrafo "Estás sin conexión...". */
    data class Preguntando(val sinConexion: Boolean) : EstadoDeCierre

    /** El cierre ya se pidió; evita pedirlo dos veces. */
    data object Cerrando : EstadoDeCierre
}

sealed interface EstadoDeEliminacion {
    data object Cerrada : EstadoDeEliminacion

    /**
     * @property sinConexion no había conexión al abrir el diálogo: agrega el párrafo que lo dice, pero el botón sigue activo.
     * @property eliminando el pedido está en curso: el diálogo no se puede cerrar.
     * @property error por qué falló el último intento; el diálogo sigue abierto y no se borró nada.
     */
    data class Abierta(
        val sinConexion: Boolean,
        val eliminando: Boolean = false,
        val error: ErrorAlEliminar? = null,
    ) : EstadoDeEliminacion
}

enum class ErrorAlEliminar { SinConexion, Otro }

/** Lo que Perfil hace una sola vez, fuera del estado. */
sealed interface EventoDePerfil {

    /** La exportación está lista: se abre la hoja de compartir del sistema con [archivo]. */
    data class CompartirExportacion(val archivo: File) : EventoDePerfil

    /** El cierre de sesión falló: el alumno se entera y puede volver a intentarlo. */
    data object ErrorAlCerrarSesion : EventoDePerfil
}
