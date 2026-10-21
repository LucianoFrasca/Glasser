package com.glasser.android.feature.alumnos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno

@Composable
fun AltaAlumnoScreen(
    onAlumnoCreado: () -> Unit,
    onVolver: () -> Unit,
    viewModel: AltaAlumnoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is AltaAlumnoEvento.NavegaAConfirmacion -> onAlumnoCreado()
            }
        }
    }

    AltaAlumnoContent(
        state = uiState,
        onVolver = onVolver,
        onNombreChange = viewModel::onNombreChange,
        onEmailChange = viewModel::onEmailChange,
        onRestriccionesChange = viewModel::onRestriccionesChange,
        onInvitarClick = viewModel::onInvitarClick,
    )
}

@Composable
fun AltaAlumnoContent(
    state: AltaAlumnoUiState,
    onVolver: () -> Unit,
    onNombreChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onRestriccionesChange: (String) -> Unit,
    onInvitarClick: () -> Unit,
) {
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.alumnos_alta_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.gallery_close),
                        onClick = onVolver,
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
                if (state.sinConexion) {
                    GlassErrorBanner(
                        message = stringResource(R.string.alumnos_alta_sin_conexion),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    GlassPrimaryButton(
                        text = stringResource(R.string.alumnos_alta_boton),
                        onClick = onInvitarClick,
                        enabled = state.puedeEnviar,
                        loading = state.enviando,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.l))

        if (state.errorGeneral != null) {
            GlassErrorBanner(
                message = stringResource(R.string.alumnos_alta_error_generico),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(GlassSpacing.l))
        }

        GlassTextField(
            value = state.nombre,
            onValueChange = onNombreChange,
            label = stringResource(R.string.alumnos_alta_campo_nombre_label),
            hint = stringResource(R.string.alumnos_alta_campo_nombre_hint),
            errorMessage = if (state.errorNombre) {
                stringResource(R.string.alumnos_alta_error_nombre_vacio)
            } else {
                null
            },
            enabled = !state.enviando,
            imeAction = ImeAction.Next,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassTextField(
            value = state.email,
            onValueChange = onEmailChange,
            label = stringResource(R.string.alumnos_alta_campo_email_label),
            hint = stringResource(R.string.alumnos_alta_campo_email_hint),
            errorMessage = when {
                state.errorEmailVacio -> stringResource(R.string.alumnos_alta_error_email_vacio)
                state.errorEmailFormato -> stringResource(R.string.alumnos_alta_error_email_formato)
                state.errorEmailEnUso -> stringResource(R.string.alumnos_alta_error_email_en_uso)
                else -> null
            },
            enabled = !state.enviando,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassTextField(
            value = state.restriccionesSalud,
            onValueChange = onRestriccionesChange,
            label = stringResource(R.string.alumnos_alta_campo_restricciones_label),
            hint = stringResource(R.string.alumnos_alta_campo_restricciones_hint),
            helperText = stringResource(R.string.alumnos_alta_campo_restricciones_ayuda),
            enabled = !state.enviando,
            imeAction = ImeAction.Done,
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

@Preview(name = "Alta — vacío", widthDp = 360, heightDp = 640)
@Composable
private fun AltaVacioPreview() {
    GlasserTheme {
        AltaAlumnoContent(
            state = AltaAlumnoUiState(),
            onVolver = {},
            onNombreChange = {},
            onEmailChange = {},
            onRestriccionesChange = {},
            onInvitarClick = {},
        )
    }
}

@Preview(name = "Alta — errores de validación", widthDp = 360, heightDp = 640)
@Composable
private fun AltaErroresPreview() {
    GlasserTheme {
        AltaAlumnoContent(
            state = AltaAlumnoUiState(
                nombre = "",
                email = "invalido",
                errorNombre = true,
                errorEmailFormato = true,
            ),
            onVolver = {},
            onNombreChange = {},
            onEmailChange = {},
            onRestriccionesChange = {},
            onInvitarClick = {},
        )
    }
}

@Preview(name = "Alta — sin conexión", widthDp = 360, heightDp = 640)
@Composable
private fun AltaSinConexionPreview() {
    GlasserTheme {
        AltaAlumnoContent(
            state = AltaAlumnoUiState(
                nombre = "Julia Pérez",
                email = "julia@mail.com",
                sinConexion = true,
            ),
            onVolver = {},
            onNombreChange = {},
            onEmailChange = {},
            onRestriccionesChange = {},
            onInvitarClick = {},
        )
    }
}
