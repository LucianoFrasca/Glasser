package com.glasser.android.feature.nutricion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Estado 31: "Plan guardado · Versión N", con el número que devolvió el servidor (spec 9.2). La única salida es
 * [onVolverAlPerfil], que lleva al detalle del alumno; el atrás del sistema hace lo mismo.
 */
@Composable
fun PlanGuardadoScreen(
    onVolverAlPerfil: () -> Unit,
    viewModel: ConstructorPlanViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resumen = state.resumenGuardado
    BackHandler(onBack = onVolverAlPerfil)
    // Sin un guardado reciente no hay nada que confirmar (por ejemplo, tras recuperar la pantalla).
    LaunchedEffect(resumen == null) { if (resumen == null) onVolverAlPerfil() }
    if (resumen != null) {
        PlanGuardadoContent(resumen = resumen, nombreAlumno = state.nombreAlumno, onVolverAlPerfil = onVolverAlPerfil)
    }
}

@Composable
fun PlanGuardadoContent(
    resumen: ResumenDePlanGuardado,
    nombreAlumno: String?,
    onVolverAlPerfil: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }

    GlassScreen {
        Spacer(Modifier.height(GlassSpacing.xxxl))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 48.dp)
            Text(
                text = stringResource(R.string.plan_guardado_titulo, resumen.version),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(foco)
                    .focusable()
                    .semantics { heading() },
            )
            Text(
                text = resources.resumenDelPlan(resumen.dias, resumen.comidas),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = nombreAlumno
                    ?.let { stringResource(R.string.plan_guardado_cuerpo, it) }
                    ?: stringResource(R.string.plan_guardado_cuerpo_sin_nombre),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
        GlassPrimaryButton(
            text = stringResource(R.string.plan_guardado_volver),
            onClick = onVolverAlPerfil,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = GlassSpacing.xxl),
        )
    }
}

@Preview(name = "Plan guardado", widthDp = 360, heightDp = 640)
@Composable
private fun PlanGuardadoPreview() {
    GlasserTheme {
        PlanGuardadoContent(ResumenDePlanGuardado(version = 4, dias = 3, comidas = 4), nombreAlumno = "Tomás Medina", onVolverAlPerfil = {})
    }
}
