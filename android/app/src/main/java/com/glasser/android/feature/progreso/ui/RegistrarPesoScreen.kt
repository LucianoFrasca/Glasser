package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPreviewSurface
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.LocalDate

/**
 * Pantalla Registrar peso (docs/diseno/progreso.md 4.2 y 6.2): el valor precargado con el último peso, la fecha ("Hoy" por
 * defecto) y "Guardar peso" en el pie. [onGuardado] recibe si no había conexión, para que Progreso lo diga; [onCerrar]
 * vuelve sin guardar (atrás del sistema también, sin pedir confirmación).
 */
@Composable
fun RegistrarPesoScreen(
    onCerrar: () -> Unit,
    onGuardado: (sinConexion: Boolean) -> Unit,
    viewModel: RegistrarPesoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val alGuardar by rememberUpdatedState(onGuardado)

    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                // La háptica de confirmación es una sola, la de Progreso al mostrar el aviso (D-150).
                is EventoDeRegistrarPeso.Guardado -> alGuardar(evento.sinConexion)
            }
        }
    }
    // Un valor inválido se anuncia también con la háptica de rechazo (progreso.md 7).
    val invalido = state.texto.isNotEmpty() && state.peso !is PesoIngresado.Valido && state.peso != PesoIngresado.Vacio
    LaunchedEffect(invalido) { if (invalido) haptic.performHapticFeedback(HapticFeedbackType.Reject) }

    RegistrarPesoContent(
        state = state,
        onCerrar = onCerrar,
        onPesoChange = viewModel::onPesoChange,
        onPesoPaso = viewModel::onPesoPaso,
        onFechaChange = viewModel::onFechaChange,
        onGuardar = viewModel::onGuardar,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistrarPesoContent(
    state: RegistrarPesoUiState,
    onCerrar: () -> Unit,
    onPesoChange: (String) -> Unit,
    onPesoPaso: (kg: Double) -> Unit,
    onFechaChange: (LocalDate) -> Unit,
    onGuardar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    var eligiendoDia by rememberSaveable { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    // El campo toma el foco (y el teclado numérico) solo si no hay un peso con el que partir.
    LaunchedEffect(state.cargado) { if (state.cargado && state.texto.isEmpty()) foco.requestFocus() }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.progreso_registrar_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.progreso_cerrar_cd),
                        onClick = onCerrar,
                    )
                },
            )
        },
        bottomBar = {
            PieDeAccionPrimaria {
                GlassPrimaryButton(
                    text = stringResource(R.string.progreso_guardar_peso),
                    onClick = onGuardar,
                    enabled = state.puedeGuardar,
                    modifier = Modifier.fillMaxWidth().imePadding(),
                )
            }
        },
    ) {
        // Mientras se lee el último peso no se dibuja nada: es de Room y llega al instante.
        if (!state.cargado) return@GlassScreen
        Spacer(Modifier.height(GlassSpacing.s))
        if (state.errorAlGuardar) {
            GlassErrorBanner(message = stringResource(R.string.progreso_error_guardar_peso))
            Spacer(Modifier.height(GlassSpacing.m))
        }
        GlassNumericField(
            value = state.texto,
            onValueChange = onPesoChange,
            label = stringResource(R.string.progreso_registrar_label),
            unit = stringResource(R.string.progreso_registrar_unidad),
            placeholder = stringResource(R.string.progreso_registrar_hint),
            accessibilityLabel = stringResource(R.string.progreso_registrar_campo_cd),
            errorMessage = state.peso.mensajeDeError(),
            onCard = false,
            focusRequester = foco,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.muyDistinto) {
            Text(
                text = stringResource(R.string.progreso_muy_distinto, formatearKg(state.ultimoPesoDecimas ?: 0)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = GlassSpacing.s),
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        val base = state.baseDelStepperDecimas
        GlassStepper(
            value = base / 10.0,
            onValueChange = onPesoPaso,
            valueText = formatearKg(base),
            valueDescription = stringResource(R.string.progreso_registrar_valor_cd, formatearKg(base)),
            decreaseLabel = stringResource(R.string.progreso_registrar_restar_cd),
            increaseLabel = stringResource(R.string.progreso_registrar_sumar_cd),
            step = PASO_DEL_STEPPER_KG,
            min = LIMITE_INFERIOR_KG,
            max = LIMITE_SUPERIOR_KG,
            unit = stringResource(R.string.progreso_registrar_unidad),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
        Text(
            text = stringResource(R.string.progreso_fecha),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(GlassSpacing.s))
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            val esOtroDia = state.fecha != state.hoy && state.fecha != state.hoy.minusDays(1)
            GlassSelectionChip(
                text = stringResource(R.string.progreso_fecha_hoy),
                selected = state.fecha == state.hoy,
                onClick = { onFechaChange(state.hoy) },
            )
            GlassSelectionChip(
                text = stringResource(R.string.progreso_fecha_ayer),
                selected = state.fecha == state.hoy.minusDays(1),
                onClick = { onFechaChange(state.hoy.minusDays(1)) },
            )
            GlassSelectionChip(
                text = if (esOtroDia) {
                    stringResource(R.string.progreso_fecha_otro_elegida, fechaConDia(state.fecha))
                } else {
                    stringResource(R.string.progreso_fecha_otro)
                },
                selected = esOtroDia,
                onClick = { eligiendoDia = true },
            )
        }
        Text(
            text = state.pesoDelDia?.let {
                stringResource(R.string.progreso_fecha_ayuda_reemplazo, fechaConDia(state.fecha), formatearKg(it))
            } ?: stringResource(R.string.progreso_fecha_ayuda, fechaConDia(state.fecha)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = GlassSpacing.s),
        )
        Spacer(Modifier.height(GlassSpacing.l))
    }

    if (eligiendoDia) {
        SelectorDeDia(
            dias = state.dias,
            hoy = state.hoy,
            elegido = state.fecha,
            onElegir = {
                eligiendoDia = false
                onFechaChange(it)
            },
            onCerrar = { eligiendoDia = false },
        )
    }
}

private const val PASO_DEL_STEPPER_KG = 0.5
private const val LIMITE_INFERIOR_KG = 20.0
private const val LIMITE_SUPERIOR_KG = 500.0

/** El mensaje de error del campo de peso, o `null` si está vacío o es válido (el vacío solo deshabilita "Guardar peso"). */
@Composable
private fun PesoIngresado.mensajeDeError(): String? = when (this) {
    PesoIngresado.Vacio, is PesoIngresado.Valido -> null
    PesoIngresado.NoEsNumero -> stringResource(R.string.progreso_error_numero)
    PesoIngresado.DemasiadosDecimales -> stringResource(R.string.progreso_error_decimales)
    PesoIngresado.FueraDeRango -> stringResource(R.string.progreso_error_rango)
}

/** "Otro día": los 7 días permitidos, en filas de 48 dp, no un calendario libre (progreso.md 4.2). */
@Composable
private fun SelectorDeDia(dias: List<LocalDate>, hoy: LocalDate, elegido: LocalDate, onElegir: (LocalDate) -> Unit, onCerrar: () -> Unit) {
    val resources = rememberResources()
    GlassDialog(
        onDismiss = onCerrar,
        titulo = stringResource(R.string.progreso_fecha_selector),
        contenido = {
            Column(modifier = Modifier.selectableGroup()) {
                dias.forEach { dia ->
                    val etiqueta = when (dia) {
                        hoy, hoy.minusDays(1) -> "${etiquetaDeDia(dia, hoy, resources)}, ${fechaCorta(dia)}"
                        else -> etiquetaDeDia(dia, hoy, resources)
                    }
                    // El elegido se distingue por la tilde y la tipografía, no solo por una de las dos; el lector lo anuncia como radio.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = GlassSpacing.MinTouchTarget)
                            .selectable(selected = dia == elegido, role = Role.RadioButton, onClick = { onElegir(dia) })
                            .padding(vertical = GlassSpacing.m),
                    ) {
                        Text(
                            text = etiqueta,
                            style = if (dia == elegido) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            color = GlasserTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (dia == elegido) {
                            GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
                        }
                    }
                }
            }
        },
        acciones = { GlassTextButton(text = stringResource(R.string.progreso_detalle_cerrar), onClick = onCerrar) },
    )
}

@Preview(name = "Registrar peso", widthDp = 360, heightDp = 760)
@Composable
private fun RegistrarPesoPreview() {
    GlassPreviewSurface {
        val hoy = LocalDate.of(2026, 10, 30)
        RegistrarPesoContent(
            state = RegistrarPesoUiState(hoy = hoy, texto = "72,5", cargado = true, ultimoPesoDecimas = 725, pesoDelDia = 730),
            onCerrar = {},
            onPesoChange = {},
            onPesoPaso = {},
            onFechaChange = {},
            onGuardar = {},
        )
    }
}
