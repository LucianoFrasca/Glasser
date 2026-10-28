package com.glasser.android.feature.entrenamiento.ui

/** Qué muestra Sesión (docs/diseno/entrenamiento.md §5.6 y §13.3). */
sealed interface SesionUiState {

    /** Room todavía no respondió. Es instantáneo; si tarda, se ve el spinner "Abriendo tu entrenamiento…". */
    data object Cargando : SesionUiState

    /** La sesión no existe, es de otra cuenta o le falta la copia del día: "No pudimos abrir este entrenamiento". */
    data object NoDisponible : SesionUiState

    /**
     * @property posicionDelDia posición del día, desde 1 ("Día 2").
     * @property nombreDelDia el que cargó el coach; puede ser "Día 2" si no le puso nombre.
     * @property ejercicios los del día en el orden de la rutina, cada uno con su reemplazo si el alumno lo cambió.
     * @property extras los ejercicios que sumó el alumno, después de los del día y en el orden en que hizo la
     * primera serie de cada uno. Un extra sin series no se muestra: existe recién cuando tiene una (spec 13.0).
     * @property sinConexion el celular no tiene red: se avisa con una línea, no con un banner de error.
     * @property proxima la serie que registra el botón del pie; `null` si no queda nada por hacer y el
     * botón pasa a "Finalizar entrenamiento". Nunca es de un extra.
     * @property seriesQueFaltan series planificadas que todavía no se hicieron.
     * @property hayAlgunaSerie ya se registró al menos una serie (cambia el cuerpo del diálogo de finalizar).
     * @property deshacer la última serie guardada, mientras se puede deshacer desde esta pantalla.
     * @property descanso el descanso corriendo, para la tarjeta que vuelve al Cronómetro; `null` si no hay.
     * @property cambiado el ejercicio que se acaba de cambiar desde el selector: la lista va a su tarjeta, la
     * enfoca y lo anuncia una sola vez (spec 13.10).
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
        val extras: List<ExtraDeSesion> = emptyList(),
        val cambiado: EjercicioCambiado? = null,
    ) : SesionUiState
}

/** El estado de un ejercicio en la lista (spec 5.6): la tarjeta y el chip dependen de él. */
enum class EstadoDeEjercicio { ACTUAL, COMPLETO, PENDIENTE }

/**
 * Un ejercicio de la copia del día con lo que se hizo, o su reemplazo.
 *
 * @property numero posición en la rutina, desde 1.
 * @property ultimaVez la primera serie de la última sesión finalizada en que lo hizo; `null` si nunca.
 * @property cargaSugeridaKg la carga que cargó el coach, `null` si no cargó ninguna (un reemplazo no la hereda).
 * @property series las series registradas, en orden, numeradas desde 1 dentro del ejercicio.
 * @property reemplazaA en un reemplazo, el nombre del ejercicio que planificó el coach; `null` en los demás.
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
    val reemplazaA: String? = null,
) {
    val seriesHechas: Int get() = series.size

    /** Solo se cambia un ejercicio sin series: con la primera serie guardada se suma un extra en su lugar (13.0). */
    val puedeCambiar: Boolean get() = series.isEmpty()
}

/**
 * Un ejercicio extra: lo sumó el alumno, no tiene series objetivo ni estado, y siempre tiene series.
 *
 * @property ejercicioRutinaId el id del ejercicio dentro de la sesión, que identifica la tarjeta y abre Registrar serie.
 * @property numero posición en la lista, a continuación de los del día.
 */
data class ExtraDeSesion(
    val ejercicioRutinaId: String,
    val numero: Int,
    val nombre: String,
    val descansoSegundos: Int,
    val ultimaVez: UltimaVezDeEjercicio?,
    val series: List<SerieDeSesion>,
) {
    val seriesHechas: Int get() = series.size
}

/** El ejercicio [ejercicioRutinaId] se acaba de cambiar: [nombreAnterior] por [nombreNuevo]. */
data class EjercicioCambiado(val ejercicioRutinaId: String, val nombreAnterior: String, val nombreNuevo: String)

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
