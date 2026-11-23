package com.glasser.android.feature.auth.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.feature.entrenamiento.ui.AvisoPorSnackbar

/**
 * Pantalla de login (parte 5, `docs/diseno/auth.md`). Delega todo el estado en [LoginViewModel];
 * el contenido visual vive en [LoginContent], sin estado propio, para poder probarlo y previsualizarlo.
 *
 * [onAbrirGaleriaDebug] es un gancho opcional (solo en builds de debug) para llegar a la galería
 * del sistema de diseño con un toque largo sobre el título, ya que esta pantalla reemplazó a la
 * galería como punto de entrada de la app. No cambia nada visible ni de copy de la pantalla.
 */
@Composable
fun LoginScreen(
    onAbrirGaleriaDebug: (() -> Unit)? = null,
    viewModel: LoginViewModel = hiltViewModel(),
    avisos: AvisosDeLoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    AvisoPorSnackbar(
        eventos = avisos.cuentaEliminada,
        mensaje = stringResource(R.string.perfil_eliminar_exito),
        snackbarHostState = snackbarHostState,
    )
    LoginContent(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onIngresarClick = viewModel::onIngresarClick,
        onAbrirGaleriaDebug = onAbrirGaleriaDebug,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LoginContent(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onIngresarClick: () -> Unit,
    onAbrirGaleriaDebug: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = GlasserTheme.colors

    GlassScreen(
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = GlassSpacing.MaxContentWidth)
                        .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.l),
                ) {
                    GlassPrimaryButton(
                        text = stringResource(R.string.auth_login_button),
                        onClick = onIngresarClick,
                        enabled = state.puedeEnviar,
                        loading = state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.xxxl))
        Text(
            text = stringResource(R.string.auth_login_title),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
            modifier = if (onAbrirGaleriaDebug != null) {
                Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = onAbrirGaleriaDebug,
                )
            } else {
                Modifier
            },
        )
        Text(
            text = stringResource(R.string.auth_login_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = GlassSpacing.s, bottom = GlassSpacing.xxl),
        )
        GlassTextField(
            value = state.email,
            onValueChange = onEmailChange,
            label = stringResource(R.string.auth_login_email_label),
            hint = stringResource(R.string.auth_login_email_hint),
            errorMessage = if (state.emailFormatoInvalido) {
                stringResource(R.string.auth_login_email_format_error)
            } else {
                null
            },
            enabled = !state.loading,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassTextField(
            value = state.password,
            onValueChange = onPasswordChange,
            label = stringResource(R.string.auth_login_password_label),
            enabled = !state.loading,
            isPassword = true,
            imeAction = ImeAction.Done,
            onDone = { if (state.puedeEnviar) onIngresarClick() },
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.error != null) {
            Spacer(Modifier.height(GlassSpacing.l))
            GlassErrorBanner(
                message = stringResource(state.error.aMensajeRes()),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

private fun LoginError.aMensajeRes(): Int = when (this) {
    LoginError.Credenciales -> R.string.auth_login_error_credenciales
    LoginError.Red -> R.string.auth_login_error_red
    LoginError.Servidor -> R.string.auth_login_error_servidor
}

@Preview(name = "Login — vacío", widthDp = 360, heightDp = 640)
@Composable
private fun LoginContentVacioPreview() {
    GlasserTheme {
        LoginContent(
            state = LoginUiState(),
            onEmailChange = {},
            onPasswordChange = {},
            onIngresarClick = {},
        )
    }
}

@Preview(name = "Login — error de credenciales", widthDp = 360, heightDp = 640)
@Composable
private fun LoginContentErrorPreview() {
    GlasserTheme {
        LoginContent(
            state = LoginUiState(
                email = "coach@glasser.com",
                password = "incorrecta",
                error = LoginError.Credenciales,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onIngresarClick = {},
        )
    }
}

@Preview(name = "Login — cargando", widthDp = 360, heightDp = 640)
@Composable
private fun LoginContentCargandoPreview() {
    GlasserTheme {
        LoginContent(
            state = LoginUiState(
                email = "coach@glasser.com",
                password = "secreta123",
                loading = true,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onIngresarClick = {},
        )
    }
}

@Preview(name = "Login — formato de email inválido", widthDp = 360, heightDp = 640)
@Composable
private fun LoginContentEmailInvalidoPreview() {
    GlasserTheme {
        LoginContent(
            state = LoginUiState(email = "coach@", emailFormatoInvalido = true),
            onEmailChange = {},
            onPasswordChange = {},
            onIngresarClick = {},
        )
    }
}

@Preview(name = "Login — fuente al 200%", widthDp = 320, heightDp = 760, fontScale = 2f)
@Composable
private fun LoginContentFuenteGrandePreview() {
    GlasserTheme {
        LoginContent(
            state = LoginUiState(error = LoginError.Red),
            onEmailChange = {},
            onPasswordChange = {},
            onIngresarClick = {},
        )
    }
}
