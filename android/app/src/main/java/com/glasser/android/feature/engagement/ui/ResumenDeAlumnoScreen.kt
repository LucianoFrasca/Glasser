package com.glasser.android.feature.engagement.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant

/**
 * El resumen semanal de un alumno, visto por el coach desde el detalle del alumno. Es la misma pantalla que "Tu semana"
 * con los textos del coach: el nombre del alumno en el título y sin acciones del alumno. Atrás vuelve al detalle.
 */
@Composable
fun ResumenDeAlumnoScreen(onVolver: () -> Unit, hayAlumno: Boolean, viewModel: ResumenDeAlumnoViewModel) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    // Sin alumno seleccionado (por ejemplo tras la muerte del proceso) no hay nada que cargar: se sale por "Volver".
    val state = if (hayAlumno) estado else viewModel.sinAlumno
    ResumenDeAlumnoContent(
        state = state,
        onVolver = onVolver,
        onSemanaAnterior = viewModel::onSemanaAnterior,
        onSemanaSiguiente = viewModel::onSemanaSiguiente,
        onReintentar = viewModel::onReintentar,
        ahora = Instant.now(),
    )
}

@Composable
fun ResumenDeAlumnoContent(
    state: ResumenDeAlumnoUiState,
    onVolver: () -> Unit,
    onSemanaAnterior: () -> Unit,
    onSemanaSiguiente: () -> Unit,
    onReintentar: () -> Unit,
    ahora: Instant,
) {
    SemanaContent(
        state = state.semana,
        vista = VistaDeResumen.Coach(state.nombre),
        onVolver = onVolver,
        onRevisarConsentimiento = null,
        onSemanaAnterior = onSemanaAnterior,
        onSemanaSiguiente = onSemanaSiguiente,
        onReintentar = onReintentar,
        ahora = ahora,
    )
}
