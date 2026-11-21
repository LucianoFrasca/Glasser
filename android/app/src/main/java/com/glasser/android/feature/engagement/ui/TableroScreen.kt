package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Desde cuántos minutos la copia del tablero se considera vieja para avisar "Actualizado hace…" mientras refresca (0.4). */
private const val MINUTOS_PARA_AVISAR = 1L

/**
 * El tablero del coach: pantalla inicial del coach y raíz de su navegación. Se refresca cada vez que se abre
 * (el backend genera las alertas al leerlo, D-159), con un antirrebote de 60 s. [consumirDesactualizado] dice, una sola vez, si
 * se vuelve de Alertas, donde pudo cambiar algo, y entonces se refresca igual. [barraInferior] es la barra de 2 destinos que arma la navegación.
 */
@Composable
fun TableroScreen(
    onAlumnoClick: (String) -> Unit,
    onVerAlumnos: () -> Unit,
    barraInferior: @Composable () -> Unit,
    consumirDesactualizado: () -> Boolean,
    viewModel: TableroViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onAbierto(forzar = consumirDesactualizado())
        onPauseOrDispose {}
    }
    TableroContent(
        state = state,
        onAlumnoClick = onAlumnoClick,
        onVerAlumnos = onVerAlumnos,
        onReintentar = viewModel::onReintentar,
        ahora = Instant.now(),
        barraInferior = barraInferior,
        onCerrarSesion = viewModel::onCerrarSesion,
        onCancelarCierre = viewModel::onCancelarCierreDeSesion,
        onConfirmarCierre = viewModel::onConfirmarCierreDeSesion,
    )
}

@Composable
fun TableroContent(
    state: TableroUiState,
    onAlumnoClick: (String) -> Unit,
    onVerAlumnos: () -> Unit,
    onReintentar: () -> Unit,
    ahora: Instant,
    barraInferior: @Composable () -> Unit,
    onCerrarSesion: () -> Unit,
    onCancelarCierre: () -> Unit,
    onConfirmarCierre: () -> Unit,
) {
    val colors = GlasserTheme.colors
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.engagement_tablero_titulo),
                action = {
                    GlassIconButton(
                        icon = R.drawable.ic_log_out,
                        contentDescription = stringResource(R.string.engagement_tablero_cerrar_sesion),
                        onClick = onCerrarSesion,
                        enabled = !state.cerrandoSesion,
                    )
                },
            )
        },
        bottomBar = barraInferior,
    ) {
        val copiaVieja = state.actualizadoEn != null &&
            (state.aviso != AvisoDeTablero.Ninguno ||
                (state.actualizando && Duration.between(state.actualizadoEn, ahora).toMinutes() >= MINUTOS_PARA_AVISAR))
        if (state.actualizadoEn != null && copiaVieja) {
            Text(
                text = textoDeAntiguedad(antiguedadDe(Duration.between(state.actualizadoEn, ahora))),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.s))
        }
        when (state.aviso) {
            AvisoDeTablero.SinConexion -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_tablero_sin_conexion_con_copia))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
            AvisoDeTablero.ConError -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_tablero_error))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
            AvisoDeTablero.Ninguno -> Unit
        }
        when (val contenido = state.contenido) {
            ContenidoDeTablero.Cargando ->
                EsqueletoDeTarjetas(cantidad = 4, descripcion = stringResource(R.string.engagement_tablero_cargando))
            ContenidoDeTablero.Vacio -> TableroVacio(onVerAlumnos)
            is ContenidoDeTablero.Alumnos -> ListaDelTablero(contenido, ahora, onAlumnoClick)
            ContenidoDeTablero.SinConexion -> MensajeCentrado(
                titulo = stringResource(R.string.engagement_tablero_sin_conexion_sin_copia),
                accion = stringResource(R.string.engagement_reintentar),
                onAccion = onReintentar,
            )
            ContenidoDeTablero.Error -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_tablero_error))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
    if (state.confirmandoCierre) {
        DialogoCerrarSesion(onCancelar = onCancelarCierre, onConfirmar = onConfirmarCierre)
    }
}

/** Confirmación de cierre de sesión: siempre se pregunta, porque volver a entrar necesita red. "Cancelar" recibe el foco. */
@Composable
private fun DialogoCerrarSesion(onCancelar: () -> Unit, onConfirmar: () -> Unit) {
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.entrenamiento_logout_titulo),
        contenido = {
            Text(
                text = stringResource(R.string.entrenamiento_logout_siempre),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_cancelar),
                onClick = onCancelar,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_confirmar),
                onClick = onConfirmar,
            )
        },
    )
}

@Composable
private fun ListaDelTablero(contenido: ContenidoDeTablero.Alumnos, ahora: Instant, onAlumnoClick: (String) -> Unit) {
    val hoy = ahora.atZone(ZoneId.systemDefault()).toLocalDate()
    if (contenido.paraMirar.isEmpty()) {
        Text(
            text = stringResource(R.string.engagement_tablero_todos_al_dia),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
    } else {
        GrupoDelTablero(
            titulo = stringResource(R.string.engagement_tablero_para_mirar, contenido.paraMirar.size),
            alumnos = contenido.paraMirar,
            hoy = hoy,
            onAlumnoClick = onAlumnoClick,
        )
    }
    if (contenido.alDia.isNotEmpty()) {
        GrupoDelTablero(
            titulo = stringResource(R.string.engagement_tablero_al_dia, contenido.alDia.size),
            alumnos = contenido.alDia,
            hoy = hoy,
            onAlumnoClick = onAlumnoClick,
        )
    }
}

@Composable
private fun GrupoDelTablero(titulo: String, alumnos: List<AlumnoEnTablero>, hoy: LocalDate, onAlumnoClick: (String) -> Unit) {
    Text(
        text = titulo,
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier
            .padding(top = GlassSpacing.l, bottom = GlassSpacing.s)
            .semantics { heading() },
    )
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
        alumnos.forEach { alumno ->
            StudentOverviewCard(alumno = alumno, hoy = hoy, onClick = { onAlumnoClick(alumno.alumnoId) })
        }
    }
}

@Composable
private fun TableroVacio(onVerAlumnos: () -> Unit) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(R.string.engagement_tablero_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = stringResource(R.string.engagement_tablero_vacio_cuerpo),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(R.string.engagement_tablero_vacio_boton),
        onClick = onVerAlumnos,
        modifier = Modifier.fillMaxWidth(),
    )
}

private val ALUMNO_PARA_MIRAR = AlumnoEnTablero(
    alumnoId = "a-1",
    nombre = "Julia Pérez",
    entrenamientosSemana = 0,
    adherenciaCentesimas = 20,
    rachaActual = 0,
    ultimaActividad = LocalDate.of(2026, 10, 29),
    inactivo = true,
    alertasAbiertas = emptyList(),
)

private val ALUMNO_AL_DIA = AlumnoEnTablero(
    alumnoId = "a-2",
    nombre = "Tomás Medina",
    entrenamientosSemana = 3,
    adherenciaCentesimas = 85,
    rachaActual = 5,
    ultimaActividad = LocalDate.of(2026, 11, 3),
    inactivo = false,
    alertasAbiertas = emptyList(),
)

@Preview(name = "Tablero", widthDp = 360, heightDp = 720)
@Composable
private fun TableroPreview() {
    GlasserTheme {
        TableroContent(
            state = TableroUiState(
                contenido = ContenidoDeTablero.Alumnos(listOf(ALUMNO_PARA_MIRAR), listOf(ALUMNO_AL_DIA)),
                actualizadoEn = Instant.parse("2026-11-03T11:55:00Z"),
                actualizando = false,
            ),
            onAlumnoClick = {},
            onVerAlumnos = {},
            onReintentar = {},
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
            barraInferior = {},
            onCerrarSesion = {},
            onCancelarCierre = {},
            onConfirmarCierre = {},
        )
    }
}

@Preview(name = "Tablero — 200 % a 320 dp", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun TableroFuenteGrandePreview() {
    GlasserTheme {
        TableroContent(
            state = TableroUiState(
                contenido = ContenidoDeTablero.Alumnos(listOf(ALUMNO_PARA_MIRAR), listOf(ALUMNO_AL_DIA)),
                aviso = AvisoDeTablero.SinConexion,
                actualizadoEn = Instant.parse("2026-11-03T11:55:00Z"),
                actualizando = false,
            ),
            onAlumnoClick = {},
            onVerAlumnos = {},
            onReintentar = {},
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
            barraInferior = {},
            onCerrarSesion = {},
            onCancelarCierre = {},
            onConfirmarCierre = {},
        )
    }
}
