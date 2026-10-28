package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso

/**
 * Qué muestra el Cronómetro de descanso (docs/diseno/entrenamiento.md §7.6). No usa red: no tiene estados de
 * error, vacío ni sincronización. Si no hay descanso, la pantalla se va (evento [EventoDeCronometro.Volver]).
 */
sealed interface CronometroUiState {

    /** Todavía no se leyó Room. Es instantáneo. */
    data object Cargando : CronometroUiState

    /**
     * @property serie la serie que abrió el descanso: "Serie {numero} registrada".
     * @property fase corriendo, por terminar o terminado: cambia el texto de estado y el color del número.
     * @property restanteSegundos lo que muestra el número, hacia arriba y hasta 600.
     * @property progreso de 0 a 1, para la barra.
     * @property totalSegundos con cada "+30 s" sumado.
     * @property puedeSumar30s con 9:30 o más de restante queda deshabilitado.
     * @property siguiente la serie que toca después; "Registrar serie {k}" la abre.
     * @property deshacer la serie recién guardada, mientras dure la ventana real de 10 s.
     */
    data class Contenido(
        val serie: SerieRegistradaEnDescanso,
        val fase: FaseDeDescanso,
        val restanteSegundos: Int,
        val progreso: Float,
        val totalSegundos: Int,
        val puedeSumar30s: Boolean,
        val siguiente: SiguienteDelCronometro,
        val deshacer: DeshacerDisponible?,
    ) : CronometroUiState
}

/** La serie que se acaba de guardar, como se muestra arriba del cronómetro. */
data class SerieRegistradaEnDescanso(
    val numero: Int,
    val ejercicioNombre: String,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
)

/**
 * La serie [numero] de [de] de [ejercicioNombre]. [cambiaDeEjercicio]: no es el mismo ejercicio que la serie
 * recién guardada, y entonces el texto arranca por el ejercicio (spec 7.8). [de] es `null` cuando la serie no tiene
 * total: en un ejercicio extra, que no tiene series objetivo, o en un planificado que ya cumplió el suyo con el día
 * completo. En ambos casos no queda nada planificado y la serie siguiente es otra serie del propio ejercicio
 * (spec 13.5, D-100).
 */
data class SiguienteDelCronometro(
    val ejercicioRutinaId: String,
    val ejercicioNombre: String,
    val numero: Int,
    val de: Int?,
    val cambiaDeEjercicio: Boolean,
) {
    /** La serie no tiene total (extra, o planificado ya cumplido): lo que sigue es sumar otra serie o finalizar. */
    val sinTotal: Boolean get() = de == null
}

/** Avisos de una sola vez del Cronómetro. */
sealed interface EventoDeCronometro {

    /** No hay (más) descanso, o se lo omitió: se vuelve a Sesión. */
    data object Volver : EventoDeCronometro

    /** "Registrar serie {k}": el descanso se cortó y hay que abrir Registrar serie de [ejercicioRutinaId]. */
    data class AbrirRegistrarSerie(val ejercicioRutinaId: String) : EventoDeCronometro

    /** Se deshizo la serie [numero]: tic leve, anuncio por TalkBack y vuelta a Sesión. */
    data class SerieDeshecha(val numero: Int) : EventoDeCronometro

    /** Pasó la ventana, o la serie ya salió: no se borró nada. */
    data object NoSePuedeDeshacer : EventoDeCronometro

    /** El descanso llegó a 00:00 con la pantalla a la vista: háptica de confirmación. */
    data object TerminoEnVivo : EventoDeCronometro
}

/**
 * El descanso, como lo muestra la tarjeta de Sesión (spec 5.4 y 7.7). Con [terminado] la tarjeta queda en
 * "Listo, seguí con la serie {siguienteNumero}" hasta que se registre esa serie o se omita el descanso. Si lo que
 * sigue es una serie sin total ([siguienteSinTotal]: de un extra o de un planificado ya cumplido, spec 13.5) dice
 * "Listo, sumá otra serie o finalizá.".
 */
data class DescansoEnSesion(
    val restanteSegundos: Int,
    val siguienteNumero: Int,
    val terminado: Boolean = false,
    val siguienteSinTotal: Boolean = false,
)
