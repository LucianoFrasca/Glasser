package com.glasser.android.feature.entrenamiento.ui

/** Qué muestra Resumen (docs/diseno/entrenamiento.md §8). */
sealed interface ResumenUiState {

    /** Room todavía no respondió: la pantalla no dibuja nada, para no mostrar ceros que no corresponden. */
    data object Cargando : ResumenUiState

    /**
     * La sesión no existe, es de otra cuenta o todavía no se finalizó: el resumen es de una sesión ya
     * finalizada (8.6). La única salida es volver a Hoy.
     */
    data object NoDisponible : ResumenUiState

    /**
     * @property nombre primer nombre del alumno; `null` si no llegó o está vacío (el titular no lo nombra).
     * @property posicionDelDia posición del día, desde 1 ("Día 2").
     * @property nombreDelDia el que cargó el coach; puede ser "Día 2" si no le puso nombre.
     * @property volumenKg suma de `peso × repeticiones` de todas las series, redondeada al kg.
     * @property series cantidad de series registradas, también las pendientes o rechazadas.
     * @property seriesRechazadas series que el servidor rechazó de forma definitiva: con 1 o más se ve el
     * banner de error, sin acciones.
     * @property envio la línea de sincronización de este entrenamiento; `null` si no hay línea (solo hay
     * series rechazadas y el banner ya lo dice).
     * @property ejerciciosCambiados ejercicios que el alumno cambió por otro y de los que hizo al menos una serie:
     * un cambio sin series no dejó nada registrado (spec 13.6).
     * @property ejerciciosExtra ejercicios que sumó el alumno y de los que hizo al menos una serie.
     */
    data class Contenido(
        val nombre: String?,
        val posicionDelDia: Int,
        val nombreDelDia: String,
        val volumenKg: Int,
        val series: Int,
        val duracion: DuracionDelResumen,
        val seriesRechazadas: Int,
        val envio: EnvioDelResumen?,
        val ejerciciosCambiados: Int = 0,
        val ejerciciosExtra: Int = 0,
    ) : ResumenUiState
}

/** Qué dice la línea de sincronización del resumen (spec 8.6). */
enum class EnvioDelResumen {
    /** Todo llegó al servidor: "Guardado y enviado.". */
    ENVIADO,

    /** Falta enviar y no hay conexión: "Guardado en tu celular. Se envía cuando haya conexión.". */
    GUARDADO_SIN_CONEXION,

    /** Falta enviar y hay conexión: "Guardado en tu celular. Enviando…". */
    ENVIANDO,
}
