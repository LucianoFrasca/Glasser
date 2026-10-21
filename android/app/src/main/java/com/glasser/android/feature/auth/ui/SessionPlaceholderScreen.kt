package com.glasser.android.feature.auth.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.auth.domain.Rol

/**
 * Pantalla transitoria post-login (parte 5, `docs/diseno/auth.md`). **No es definitiva:** se
 * reemplaza en la parte 6 por el panel del coach y en la parte 10 por la pantalla Hoy del alumno.
 * Mientras tanto confirma que el login funcionó (nombre y rol) y ofrece la única acción posible:
 * cerrar sesión.
 */
@Composable
fun SessionPlaceholderScreen(
    state: SessionPlaceholderUiState,
    viewModel: SessionPlaceholderViewModel = hiltViewModel(),
) {
    SessionPlaceholderContent(
        state = state,
        onCerrarSesionClick = viewModel::onCerrarSesionClick,
    )
}

@Composable
fun SessionPlaceholderContent(
    state: SessionPlaceholderUiState,
    onCerrarSesionClick: () -> Unit,
) {
    val colors = GlasserTheme.colors

    GlassScreen(
        topBar = { GlassTopBar(title = stringResource(R.string.auth_session_title)) },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = GlassSpacing.MaxContentWidth)
                    .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.l),
            ) {
                GlassPrimaryButton(
                    text = stringResource(R.string.auth_session_logout_button),
                    onClick = onCerrarSesionClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.xl))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            if (state.nombre != null) {
                Text(
                    text = stringResource(R.string.auth_session_greeting, state.nombre),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(GlassSpacing.s))
                GlassStatusChip(
                    text = stringResource(state.rol.aEtiquetaRes()),
                    tone = GlassStatusTone.Info,
                )
            } else {
                Text(
                    text = stringResource(R.string.auth_session_sin_datos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            }
        }
        Text(
            text = stringResource(R.string.auth_session_nota_provisoria),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = GlassSpacing.l),
        )
    }
}

private fun Rol?.aEtiquetaRes(): Int = when (this) {
    Rol.ALUMNO -> R.string.auth_session_role_alumno
    Rol.COACH, null -> R.string.auth_session_role_coach
}

@Preview(name = "Post-login — coach", widthDp = 360, heightDp = 640)
@Composable
private fun SessionPlaceholderContentCoachPreview() {
    GlasserTheme {
        SessionPlaceholderContent(
            state = SessionPlaceholderUiState(nombre = "Tomás Molina", rol = Rol.COACH),
            onCerrarSesionClick = {},
        )
    }
}

@Preview(name = "Post-login — alumno", widthDp = 360, heightDp = 640)
@Composable
private fun SessionPlaceholderContentAlumnoPreview() {
    GlasserTheme {
        SessionPlaceholderContent(
            state = SessionPlaceholderUiState(nombre = "Lu Fraga", rol = Rol.ALUMNO),
            onCerrarSesionClick = {},
        )
    }
}

@Preview(name = "Post-login — defensivo (sin datos)", widthDp = 360, heightDp = 640)
@Composable
private fun SessionPlaceholderContentSinDatosPreview() {
    GlasserTheme {
        SessionPlaceholderContent(
            state = SessionPlaceholderUiState(nombre = null, rol = null),
            onCerrarSesionClick = {},
        )
    }
}

@Preview(name = "Post-login — fuente al 200%", widthDp = 320, heightDp = 760, fontScale = 2f)
@Composable
private fun SessionPlaceholderContentFuenteGrandePreview() {
    GlasserTheme {
        SessionPlaceholderContent(
            state = SessionPlaceholderUiState(nombre = "Tomás Alejandro Molina", rol = Rol.COACH),
            onCerrarSesionClick = {},
        )
    }
}
