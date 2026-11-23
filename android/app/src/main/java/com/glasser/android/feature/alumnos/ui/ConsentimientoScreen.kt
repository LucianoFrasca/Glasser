package com.glasser.android.feature.alumnos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar

@Composable
fun ConsentimientoScreen(
    onAceptado: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ConsentimientoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is ConsentimientoEvento.NavegaAHoy -> onAceptado()
                is ConsentimientoEvento.CerroSesion -> onLogout()
            }
        }
    }

    ConsentimientoContent(
        state = uiState,
        onAceptar = viewModel::onAceptar,
        onCerrarSesion = viewModel::onCerrarSesion,
        onAbrirDialogoTextoCompleto = viewModel::onAbrirDialogoTextoCompleto,
        onCerrarDialogoTextoCompleto = viewModel::onCerrarDialogoTextoCompleto,
    )
}

@Composable
fun ConsentimientoContent(
    state: ConsentimientoUiState,
    onAceptar: () -> Unit,
    onCerrarSesion: () -> Unit,
    onAbrirDialogoTextoCompleto: () -> Unit,
    onCerrarDialogoTextoCompleto: () -> Unit,
) {
    // Hasta que Room responde (milisegundos) no se dibuja nada, ni siquiera un spinner: el arranque en
    // frío ya pasó por dos pantallas vacías con el mismo fondo y un spinner acá sería un destello.
    if (state.cargando) {
        GlassScreen {}
        return
    }

    val colors = GlasserTheme.colors

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.alumnos_consentimiento_titulo),
                action = {
                    GlassTextButton(
                        text = stringResource(R.string.alumnos_consentimiento_cerrar_sesion),
                        onClick = onCerrarSesion,
                    )
                },
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = GlassSpacing.MaxContentWidth)
                    .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.l),
            ) {
                GlassPrimaryButton(
                    text = stringResource(R.string.alumnos_consentimiento_aceptar),
                    onClick = onAceptar,
                    loading = state.aceptando,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.l))

        if (state.error != null) {
            GlassErrorBanner(
                message = stringResource(R.string.alumnos_consentimiento_error),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(GlassSpacing.l))
        }

        Text(
            text = state.coachNombre
                ?.let { stringResource(R.string.alumnos_consentimiento_cuerpo, it) }
                ?: stringResource(R.string.alumnos_consentimiento_cuerpo_sin_nombre),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassTextButton(
            text = stringResource(R.string.alumnos_consentimiento_leer_mas),
            onClick = onAbrirDialogoTextoCompleto,
            showChevron = true,
        )

        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    if (state.mostrarDialogoTextoCompleto) {
        GlassDialog(
            onDismiss = onCerrarDialogoTextoCompleto,
            titulo = stringResource(R.string.alumnos_consentimiento_dialogo_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.alumnos_consentimiento_dialogo_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(
                    text = stringResource(R.string.alumnos_consentimiento_dialogo_cerrar),
                    onClick = onCerrarDialogoTextoCompleto,
                )
            },
        )
    }
}

@Preview(name = "Consentimiento — contenido", widthDp = 360, heightDp = 640)
@Composable
private fun ConsentimientoPreview() {
    GlasserTheme {
        ConsentimientoContent(
            state = ConsentimientoUiState(cargando = false, coachNombre = "Lucas"),
            onAceptar = {},
            onCerrarSesion = {},
            onAbrirDialogoTextoCompleto = {},
            onCerrarDialogoTextoCompleto = {},
        )
    }
}
