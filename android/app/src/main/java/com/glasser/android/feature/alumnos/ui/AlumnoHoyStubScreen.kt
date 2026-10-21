package com.glasser.android.feature.alumnos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTopBar

/** Stub para la parte 10 — pantalla "Hoy" del alumno. */
@Composable
fun AlumnoHoyStubScreen() {
    GlassScreen(
        topBar = {
            GlassTopBar(title = stringResource(R.string.alumno_hoy_titulo))
        },
    ) {
        Text(
            text = stringResource(R.string.alumno_hoy_cuerpo),
            style = MaterialTheme.typography.bodyLarge,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

@Preview(name = "AlumnoHoy — stub", widthDp = 360, heightDp = 480)
@Composable
private fun AlumnoHoyStubPreview() {
    GlasserTheme { AlumnoHoyStubScreen() }
}
