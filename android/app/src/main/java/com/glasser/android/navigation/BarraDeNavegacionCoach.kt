package com.glasser.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glasser.android.R
import com.glasser.android.core.designsystem.components.GlassBottomNav
import com.glasser.android.core.designsystem.components.GlassNavDestination

/** Destinos de la barra inferior del coach, en el orden en que se muestran (D-164). */
internal enum class DestinoCoach { TABLERO, ALUMNOS }

/**
 * La barra inferior del coach: Tablero y Alumnos. Se muestra solo en esas dos pantallas; el detalle del alumno y todo lo que
 * cuelga de él (alertas, resumen, constructores) van sin barra. Rutinas y Planes se abren desde el detalle del alumno.
 */
@Composable
internal fun BarraDeNavegacionCoach(
    seleccionado: DestinoCoach,
    onIrATablero: () -> Unit,
    onIrAAlumnos: () -> Unit,
) {
    val destinos = listOf(
        GlassNavDestination(stringResource(R.string.engagement_nav_tablero), R.drawable.ic_layout_dashboard),
        GlassNavDestination(stringResource(R.string.engagement_nav_alumnos), R.drawable.ic_users),
    )
    GlassBottomNav(
        destinations = destinos,
        selectedIndex = seleccionado.ordinal,
        onSelect = { indice ->
            when (DestinoCoach.entries[indice]) {
                DestinoCoach.TABLERO -> onIrATablero()
                DestinoCoach.ALUMNOS -> onIrAAlumnos()
            }
        },
    )
}
