package com.glasser.android.feature.engagement.ui

/**
 * Quién mira el resumen semanal. El alumno lo ve en segunda persona ("Entrenaste 4 veces") y el coach, en tercera
 * ("Entrenó 4 veces"), con el nombre del alumno en el título y sin acciones del alumno (engagement.md 4.2 y 6.2). La
 * pantalla y [WeekSummaryContent] son las mismas: solo cambian los textos.
 */
internal sealed interface VistaDeResumen {

    /** El alumno viendo su propio resumen ("Tu semana"). */
    data object Alumno : VistaDeResumen

    /** El coach viendo el resumen de un alumno. [nombre] sale del tablero cacheado y es `null` si no está. */
    data class Coach(val nombre: String?) : VistaDeResumen
}
