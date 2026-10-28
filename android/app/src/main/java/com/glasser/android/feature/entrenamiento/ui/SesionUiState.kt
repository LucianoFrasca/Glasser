package com.glasser.android.feature.entrenamiento.ui

/** Qué muestra Sesión (docs/diseno/entrenamiento.md §5.6). */
sealed interface SesionUiState {

    /** Room todavía no respondió. Es instantáneo; si tarda, se ve el spinner "Abriendo tu entrenamiento…". */
    data object Cargando : SesionUiState

    /** La sesión no existe, es de otra cuenta o le falta la copia del día: "No pudimos abrir este entrenamiento". */
    data object NoDisponible : SesionUiState

    /**
     * @property posicionDelDia posición del día, desde 1 ("Día 2").
     * @property nombreDelDia el que cargó el coach; puede ser "Día 2" si no le puso nombre.
     * @property sinConexion el celular no tiene red: se avisa con una línea, no con un banner de error.
     * @property proxima la serie que registra el botón del pie; `null` si no queda nada por hacer y el
     * botón pasa a "Finalizar entrenamiento".
     * @property seriesQueFaltan series planificadas que todavía no se hicieron.
     * @property hayAlgunaSerie ya se registró al menos una serie (cambia el cuerpo del diálogo de finalizar).
     * @property deshacer la última serie guardada, mientras se puede deshacer desde esta pantalla.
     * @property descanso el descanso corriendo, para la tarjeta que vuelve al Cronómetro; `null` si no hay.
     * @property confirmandoFinalizar el diálogo "¿Finalizar el entrenamiento?" está abierto.
     * @property finalizando ya se pidió finalizar; evita pedirlo dos veces.
     */
    data class Contenido(
        val posicionDelDia: Int,
        val nombreDelDia: String,
        val ejercicios: List<EjercicioDeSesion>,
        val sinConexion: Boolean,
        val proxima: ProximaSerie?,
        val seriesQueFaltan: Int,
        val hayAlgunaSerie: Boolean,
        val deshacer: DeshacerDisponible?,
        val confirmandoFinalizar: Boolean,
        val finalizando: Boolean,
        val descanso: DescansoEnSesion? = null,
    ) : SesionUiState
}

/** El estado de un ejercicio en la lista (spec 5.6): la tarjeta y el chip dependen de él. */
enum class EstadoDeEjercicio { ACTUAL, COMPLETO, PENDIENTE }

/**
 * Un ejercicio de la copia del día con lo que se hizo.
 *
 * @property numero posición en la rutina, desde 1.
 * @property ultimaVez la primera serie de la última sesión finalizada en que lo hizo; `null` si nunca.
 * @property cargaSugeridaKg la carga que cargó el coach, `null` si no cargó ninguna.
 * @property series las series registradas, en orden, numeradas desde 1 dentro del ejercicio.
 */
data class EjercicioDeSesion(
    val ejercicioRutinaId: String,
    val numero: Int,
    val nombre: String,
    val estado: EstadoDeEjercicio,
    val seriesPlanificadas: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val ultimaVez: UltimaVezDeEjercicio?,
    val cargaSugeridaKg: Double?,
    val nota: String?,
    val series: List<SerieDeSesion>,
) {
    val seriesHechas: Int get() = series.size
}

/** Peso en centésimas de kg y repeticiones de una serie de una sesión anterior. */
data class UltimaVezDeEjercicio(val pesoCentesimasKg: Int, val repeticiones: Int)

/** Una serie registrada. [numero] es dentro del ejercicio. [marca] dice si falta enviarla. */
data class SerieDeSesion(
    val numero: Int,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    val marca: MarcaDeEnvio,
)

/** La serie que registra el botón del pie: la número [numero] de [ejercicioNombre]. */
data class ProximaSerie(
    val ejercicioRutinaId: String,
    val ejercicioNombre: String,
    val numero: Int,
)

/** La serie [serieId] se puede deshacer: es la número [numero] de [ejercicioNombre] (spec 5.7 y 5.9). */
data class DeshacerDisponible(
    val serieId: String,
    val ejercicioRutinaId: String,
    val ejercicioNombre: String,
    val numero: Int,
)

/** Avisos de una sola vez de Sesión. */
sealed interface EventoDeSesion {

    /** Se deshizo la serie [numero]: tic leve y anuncio por TalkBack. */
    data class SerieDeshecha(val numero: Int) : EventoDeSesion

    /** Pasó la ventana, o la serie ya salió: no se borró nada. */
    data object NoSePuedeDeshacer : EventoDeSesion

    /** La sesión se finalizó: hay que salir de la pantalla. */
    data object Finalizada : EventoDeSesion

    /** No se pudo finalizar (falla al escribir en el celular): el botón vuelve a estar disponible. */
    data object NoSePudoFinalizar : EventoDeSesion
}
