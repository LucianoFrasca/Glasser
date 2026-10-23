package com.glasser.android.feature.rutinas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import com.glasser.android.feature.rutinas.domain.LimitesRutina

/**
 * Pantalla D del constructor: series, repeticiones, descanso, carga sugerida y RIR de un ejercicio.
 * [onVolver] sube un nivel sin guardar; [onConfirmado] se llama cuando el ejercicio ya quedó en el
 * día y hay que volver a la pantalla del día.
 */
@Composable
fun ParametrosEjercicioScreen(
    onVolver: () -> Unit,
    onConfirmado: () -> Unit,
    viewModel: ConstructorRutinaViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val formulario = state.formulario
    var mostrarDescartar by rememberSaveable { mutableStateOf(false) }

    // Sin formulario (por ejemplo, al restaurar la pantalla sin borrador, o recién confirmado) se vuelve al día.
    LaunchedEffect(formulario == null) { if (formulario == null) onConfirmado() }
    if (formulario == null) return

    val pedirSalida = { if (formulario.hayCambios) mostrarDescartar = true else onVolver() }
    BackHandler(enabled = !mostrarDescartar, onBack = pedirSalida)

    ParametrosEjercicioContent(
        formulario = formulario,
        mostrarDescartar = mostrarDescartar,
        onVolver = pedirSalida,
        onSeriesChange = viewModel::onSeriesChange,
        onRepeticionesChange = viewModel::onRepeticionesChange,
        onDescansoChange = viewModel::onDescansoChange,
        onCargaChange = viewModel::onCargaChange,
        onPideRirChange = viewModel::onPideRirChange,
        onConfirmar = { if (viewModel.confirmarFormulario()) onConfirmado() },
        onSeguirEditando = { mostrarDescartar = false },
        onDescartar = {
            mostrarDescartar = false
            onVolver()
        },
    )
}

@Composable
fun ParametrosEjercicioContent(
    formulario: FormularioEjercicio,
    mostrarDescartar: Boolean,
    onVolver: () -> Unit,
    onSeriesChange: (Int) -> Unit,
    onRepeticionesChange: (Int) -> Unit,
    onDescansoChange: (Int) -> Unit,
    onCargaChange: (String) -> Unit,
    onPideRirChange: (Boolean) -> Unit,
    onConfirmar: () -> Unit,
    onSeguirEditando: () -> Unit,
    onDescartar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = formulario.ejercicio.nombre,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.rutinas_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        GlassStatusChip(text = formulario.ejercicio.grupoMuscular.nombre)

        Bloque(stringResource(R.string.rutinas_params_series)) {
            GlassStepper(
                value = formulario.series.toDouble(),
                onValueChange = { onSeriesChange(it.toInt()) },
                valueText = formulario.series.toString(),
                valueDescription = pluralStringResource(R.plurals.rutinas_series_hablado, formulario.series, formulario.series),
                decreaseLabel = stringResource(R.string.rutinas_params_series_menos),
                increaseLabel = stringResource(R.string.rutinas_params_series_mas),
                min = LimitesRutina.SERIES.first.toDouble(),
                max = LimitesRutina.SERIES.last.toDouble(),
            )
        }
        Bloque(stringResource(R.string.rutinas_params_repeticiones)) {
            GlassStepper(
                value = formulario.repeticiones.toDouble(),
                onValueChange = { onRepeticionesChange(it.toInt()) },
                valueText = formulario.repeticiones.toString(),
                valueDescription = pluralStringResource(
                    R.plurals.rutinas_repeticiones_hablado,
                    formulario.repeticiones,
                    formulario.repeticiones,
                ),
                decreaseLabel = stringResource(R.string.rutinas_params_repeticiones_menos),
                increaseLabel = stringResource(R.string.rutinas_params_repeticiones_mas),
                min = LimitesRutina.REPETICIONES.first.toDouble(),
                max = LimitesRutina.REPETICIONES.last.toDouble(),
            )
        }
        Bloque(stringResource(R.string.rutinas_params_descanso)) {
            GlassStepper(
                value = formulario.descansoSegundos.toDouble(),
                onValueChange = { onDescansoChange(it.toInt()) },
                valueFormatter = { resources.descansoCorto(it.toInt()) },
                valueDescription = resources.descansoHablado(formulario.descansoSegundos),
                decreaseLabel = stringResource(R.string.rutinas_params_descanso_menos),
                increaseLabel = stringResource(R.string.rutinas_params_descanso_mas),
                step = LimitesRutina.PASO_DESCANSO_SEGUNDOS.toDouble(),
                min = LimitesRutina.DESCANSO_SEGUNDOS.first.toDouble(),
                max = LimitesRutina.DESCANSO_SEGUNDOS.last.toDouble(),
            )
        }
        Bloque(stringResource(R.string.rutinas_params_carga_titulo)) {
            GlassNumericField(
                value = formulario.cargaTexto,
                onValueChange = onCargaChange,
                label = stringResource(R.string.rutinas_params_carga_label),
                keyboardType = KeyboardType.Decimal,
                onCard = false,
                errorMessage = if (formulario.cargaInvalida) stringResource(R.string.rutinas_params_carga_error) else null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.rutinas_params_carga_ayuda),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }

        Spacer(Modifier.height(GlassSpacing.xl))
        GlassSelectionChip(
            text = stringResource(R.string.rutinas_params_rir),
            selected = formulario.pideRir,
            onClick = { onPideRirChange(!formulario.pideRir) },
            multiple = true,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(R.string.rutinas_params_rir_ayuda),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        Spacer(Modifier.height(GlassSpacing.xxl))
        GlassPrimaryButton(
            text = stringResource(
                if (formulario.esEdicion) R.string.rutinas_params_guardar_cambios else R.string.rutinas_params_agregar,
            ),
            onClick = onConfirmar,
            enabled = formulario.esValido,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    if (mostrarDescartar) {
        GlassDialog(
            onDismiss = onSeguirEditando,
            titulo = stringResource(R.string.rutinas_params_descartar_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.rutinas_params_descartar_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_descartar_seguir), onClick = onSeguirEditando)
                GlassDestructiveButton(
                    text = stringResource(R.string.rutinas_descartar_confirmar),
                    onClick = onDescartar,
                    modifier = Modifier,
                )
            },
        )
    }
}

/** Etiqueta (sobre el degradé, en `textPrimary`) y debajo su control. */
@Composable
private fun Bloque(etiqueta: String, control: @Composable () -> Unit) {
    Spacer(Modifier.height(GlassSpacing.xl))
    Text(
        text = etiqueta,
        style = MaterialTheme.typography.labelMedium,
        color = GlasserTheme.colors.textPrimary,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Column { control() }
}

private val PRESS = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

@Preview(name = "Parámetros — alta", widthDp = 360, heightDp = 800)
@Composable
private fun ParametrosAltaPreview() {
    GlasserTheme {
        ParametrosEjercicioContent(
            formulario = FormularioEjercicio.alta(PRESS),
            mostrarDescartar = false,
            onVolver = {},
            onSeriesChange = {},
            onRepeticionesChange = {},
            onDescansoChange = {},
            onCargaChange = {},
            onPideRirChange = {},
            onConfirmar = {},
            onSeguirEditando = {},
            onDescartar = {},
        )
    }
}

@Preview(name = "Parámetros — carga inválida", widthDp = 360, heightDp = 800)
@Composable
private fun ParametrosCargaInvalidaPreview() {
    GlasserTheme {
        ParametrosEjercicioContent(
            formulario = FormularioEjercicio.edicion(0, BorradorEjercicio(PRESS, 4, 8, 8, 150, 60.0, true)).conCarga("1000"),
            mostrarDescartar = false,
            onVolver = {},
            onSeriesChange = {},
            onRepeticionesChange = {},
            onDescansoChange = {},
            onCargaChange = {},
            onPideRirChange = {},
            onConfirmar = {},
            onSeguirEditando = {},
            onDescartar = {},
        )
    }
}
