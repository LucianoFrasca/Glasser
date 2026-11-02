package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.nutricion.domain.AlimentoBorrador
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.LimitesPlan
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Pantalla "Alimentos de la comida" (frame 19, spec 13 punto 7): se abre al tocar la comida en B. [onAgregarAlimento]
 * lleva al selector (D); tocar un alimento abre la hoja de parámetros para editarlo o quitarlo.
 */
@Composable
fun PlanAlimentosComidaScreen(
    onVolver: () -> Unit,
    onAgregarAlimento: () -> Unit,
    viewModel: ConstructorPlanViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val focosDeAlimentos = remember { mutableMapOf<Long, FocusRequester>() }

    AvisosDelPlan(viewModel.eventos, snackbarHostState, viewModel::deshacer)
    // Si la comida ya no está (por ejemplo, tras recuperar la pantalla), no hay nada que mostrar.
    LaunchedEffect(state.comida == null) { if (state.comida == null) onVolver() }

    PlanAlimentosComidaContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onAgregarAlimento = onAgregarAlimento,
        onEditarAlimento = viewModel::editarAlimento,
        onPorcionElegida = viewModel::onPorcionElegida,
        onAlternarPorciones = viewModel::alternarEleccionDePorcion,
        onCantidadChange = viewModel::onCantidadChange,
        onCantidadPaso = viewModel::onCantidadPaso,
        onConfirmarFormulario = {
            if (viewModel.confirmarFormulario()) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        },
        onQuitarAlimento = viewModel::quitarAlimentoEnEdicion,
        onCerrarFormulario = viewModel::cerrarFormulario,
        focosDeAlimentos = focosDeAlimentos,
    )
}

@Composable
fun PlanAlimentosComidaContent(
    state: ConstructorPlanUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onAgregarAlimento: () -> Unit,
    onEditarAlimento: (Long) -> Unit,
    onPorcionElegida: (String) -> Unit,
    onAlternarPorciones: () -> Unit,
    onCantidadChange: (String) -> Unit,
    onCantidadPaso: (Double) -> Unit,
    onConfirmarFormulario: () -> Unit,
    onQuitarAlimento: () -> Unit,
    onCerrarFormulario: () -> Unit,
    focosDeAlimentos: MutableMap<Long, FocusRequester> = remember { mutableMapOf() },
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val comida = state.comida
    val titulo = comida?.nombreLimpio?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.plan_comida_sin_nombre)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = titulo,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.plan_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = { SnackbarHost(hostState = snackbarHostState) },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        if (comida != null) {
            val editable = !state.guardando
            Text(
                text = resources.macrosDelPlan(comida.totales),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.semantics { contentDescription = resources.macrosDelPlanHablados(comida.totales) },
            )
            Spacer(Modifier.height(GlassSpacing.m))
            if (comida.alimentos.isEmpty()) {
                SinAlimentos()
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                    comida.alimentos.forEach { alimento ->
                        FilaDeAlimentoDelPlan(
                            alimento = alimento,
                            editable = editable,
                            foco = remember(alimento.clave) { focosDeAlimentos.getOrPut(alimento.clave) { FocusRequester() } },
                        ) { onEditarAlimento(alimento.clave) }
                    }
                }
            }
            Spacer(Modifier.height(GlassSpacing.l))
            GlassPrimaryButton(
                text = stringResource(R.string.plan_alimentos_agregar),
                onClick = onAgregarAlimento,
                enabled = state.puedeAgregarAlimento && editable,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!state.puedeAgregarAlimento) {
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = stringResource(R.string.plan_alimentos_tope, LimitesPlan.ALIMENTOS_POR_COMIDA.last),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    // La hoja de edición vive acá; la de un alimento nuevo, en el selector.
    state.formulario?.takeIf { it.esEdicion }?.let { formulario ->
        ParametrosAlimentoSheet(
            formulario = formulario,
            onPorcionElegida = onPorcionElegida,
            onAlternarPorciones = onAlternarPorciones,
            onCantidadChange = onCantidadChange,
            onCantidadPaso = onCantidadPaso,
            onConfirmar = onConfirmarFormulario,
            onQuitar = onQuitarAlimento,
            onCerrar = onCerrarFormulario,
            devolverFoco = formulario.claveEnEdicion?.let { focosDeAlimentos[it] },
        )
    }
}

@Composable
private fun SinAlimentos() {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.l))
    Text(
        text = stringResource(R.string.plan_alimentos_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = stringResource(R.string.plan_alimentos_vacio_cuerpo),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** Un alimento de la comida: toda la fila es un solo foco y un solo toque, que abre sus parámetros (spec 5.7). */
@Composable
private fun FilaDeAlimentoDelPlan(alimento: AlimentoBorrador, editable: Boolean, foco: FocusRequester, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val hablado = "${resources.alimentoDelPlanHablado(alimento)}, ${resources.macrosDelPlanHablados(alimento.macros)}"
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .focusRequester(foco)
            .semantics { if (editable) contentDescription = hablado },
        variant = GlassCardVariant.Small,
        onClick = onClick,
        enabled = editable,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = alimento.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(
                    text = stringResource(
                        R.string.plan_alimento_cantidad,
                        formatearCentesimas(alimento.cantidadCentesimas),
                        alimento.porcionDescripcion,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Text(
                    text = resources.macrosDelPlan(alimento.macros),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            }
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
    }
}

@Preview(name = "Alimentos de la comida - vacía", widthDp = 360, heightDp = 640)
@Composable
private fun PlanAlimentosVaciaPreview() {
    val borrador = BorradorPlan()
        .agregarDia(DiaDeLaSemana.LUNES)
        .agregarComida(DiaDeLaSemana.LUNES, "Desayuno")
    GlasserTheme {
        PlanAlimentosComidaContent(
            state = ConstructorPlanUiState(
                precarga = PrecargaPlan.Lista,
                borrador = borrador,
                diaActual = DiaDeLaSemana.LUNES,
                comidaActual = borrador.dias.first().comidas.first().clave,
            ),
            snackbarHostState = SnackbarHostState(),
            onVolver = {},
            onAgregarAlimento = {},
            onEditarAlimento = {},
            onPorcionElegida = {},
            onAlternarPorciones = {},
            onCantidadChange = {},
            onCantidadPaso = {},
            onConfirmarFormulario = {},
            onQuitarAlimento = {},
            onCerrarFormulario = {},
        )
    }
}
