package com.glasser.android.feature.nutricion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.nutricion.domain.Alimento

/** Desde esta escala de fuente los campos numéricos pasan de dos por fila a uno (spec 7.9). */
private const val ESCALA_PARA_UNA_COLUMNA = 1.3f

/**
 * Pantalla Carga manual (docs/diseno/nutricion.md 7). [onCargado] recibe el alimento guardado (o el que el alumno
 * ya tenía con ese código) y el origen; [onAtras] vuelve a donde se abrió, y con datos escritos antes pregunta.
 */
@Composable
fun CargarAlimentoScreen(
    onAtras: () -> Unit,
    onCargado: (Alimento, OrigenDelAlimento) -> Unit,
    viewModel: CargarAlimentoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val alCargar by rememberUpdatedState(onCargado)
    val focos = remember { CampoDeAlimento.entries.associateWith { FocusRequester() } }
    val alAtras = { if (state.hayCambios) viewModel.onPedirSalida() else onAtras() }

    BackHandler(enabled = state.hayCambios, onBack = alAtras)
    LaunchedEffect(viewModel) {
        viewModel.cargado.collect {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            alCargar(it.alimento, it.origen)
        }
    }
    LaunchedEffect(viewModel) { viewModel.foco.collect { focos.getValue(it).requestFocus() } }

    CargarAlimentoContent(
        state = state,
        focos = focos,
        onAtras = alAtras,
        onDescartar = onAtras,
        onCampoChange = viewModel::onCampoChange,
        onCampoSalio = viewModel::onCampoSalio,
        onGuardar = viewModel::onGuardar,
        onUsarElQueYaCargaste = viewModel::onUsarElQueYaCargaste,
        onSeguirEditando = viewModel::onSeguirEditando,
    )
}

@Composable
fun CargarAlimentoContent(
    state: CargarAlimentoUiState,
    focos: Map<CampoDeAlimento, FocusRequester>,
    onAtras: () -> Unit,
    onDescartar: () -> Unit,
    onCampoChange: (CampoDeAlimento, String) -> Unit,
    onCampoSalio: (CampoDeAlimento) -> Unit,
    onGuardar: () -> Unit,
    onUsarElQueYaCargaste: () -> Unit,
    onSeguirEditando: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val unaColumna = LocalDensity.current.fontScale > ESCALA_PARA_UNA_COLUMNA

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.nutricion_cargar_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.nutricion_registrar_volver_cd),
                        onClick = onAtras,
                    )
                },
            )
        },
        bottomBar = {
            PieDeAccionPrimaria {
                GlassPrimaryButton(
                    text = stringResource(R.string.nutricion_cargar_guardar),
                    onClick = onGuardar,
                    enabled = state.puedeGuardar,
                    loading = state.guardando,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        if (state.sinConexion) {
            GlassErrorBanner(message = stringResource(R.string.nutricion_cargar_sin_conexion))
            Spacer(Modifier.height(GlassSpacing.m))
        }
        if (state.errorAlGuardar) {
            GlassErrorBanner(message = stringResource(R.string.nutricion_cargar_error_guardar))
            Spacer(Modifier.height(GlassSpacing.m))
        }

        CampoDeTexto(state, CampoDeAlimento.NOMBRE, R.string.nutricion_cargar_nombre, focos, onCampoChange, onCampoSalio)
        Spacer(Modifier.height(GlassSpacing.m))
        CampoDeTexto(state, CampoDeAlimento.MARCA, R.string.nutricion_cargar_marca, focos, onCampoChange, onCampoSalio)
        Spacer(Modifier.height(GlassSpacing.m))
        CampoDeTexto(
            state, CampoDeAlimento.CODIGO, R.string.nutricion_cargar_codigo, focos, onCampoChange, onCampoSalio,
            teclado = KeyboardType.Number,
        )
        if (state.codigoYaCargado) {
            GlassTextButton(
                text = stringResource(R.string.nutricion_cargar_usar_el_que_ya_cargaste),
                onClick = onUsarElQueYaCargaste,
                tone = GlassTextButtonTone.Accent,
            )
        }

        Spacer(Modifier.height(GlassSpacing.l))
        Text(
            text = stringResource(R.string.nutricion_cargar_valores),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(GlassSpacing.s))
        val valores = listOf(
            Triple(CampoDeAlimento.KCAL, R.string.nutricion_cargar_kcal, R.string.nutricion_cargar_kcal_cd),
            Triple(CampoDeAlimento.PROTEINAS, R.string.nutricion_cargar_proteinas, R.string.nutricion_cargar_proteinas_cd),
            Triple(CampoDeAlimento.CARBOHIDRATOS, R.string.nutricion_cargar_carbohidratos, R.string.nutricion_cargar_carbohidratos_cd),
            Triple(CampoDeAlimento.GRASAS, R.string.nutricion_cargar_grasas, R.string.nutricion_cargar_grasas_cd),
        )
        valores.chunked(if (unaColumna) 1 else 2).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s), verticalAlignment = Alignment.Top) {
                fila.forEach { (campo, etiqueta, descripcion) ->
                    CampoNumerico(
                        state, campo, etiqueta, descripcion, focos, onCampoChange, onCampoSalio,
                        ultimo = campo == CampoDeAlimento.GRASAS,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(GlassSpacing.s))
        }

        Spacer(Modifier.height(GlassSpacing.s))
        Row(verticalAlignment = Alignment.Top) {
            GlassIcon(icon = R.drawable.ic_info, tint = colors.textSecondary, size = 16.dp, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(GlassSpacing.s))
            Text(
                text = stringResource(R.string.nutricion_cargar_privado),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    if (state.confirmandoSalida) {
        val foco = remember { FocusRequester() }
        GlassDialog(
            onDismiss = onSeguirEditando,
            titulo = stringResource(R.string.nutricion_cargar_descartar_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.nutricion_cargar_descartar_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                LaunchedEffect(Unit) { foco.requestFocus() }
                GlassTextButton(
                    text = stringResource(R.string.nutricion_registrar_seguir_editando),
                    onClick = onSeguirEditando,
                    tone = GlassTextButtonTone.Accent,
                    modifier = Modifier.focusRequester(foco),
                )
                GlassTextButton(text = stringResource(R.string.nutricion_registrar_descartar), onClick = onDescartar)
            },
        )
    }
}

@Composable
private fun mensajeDe(error: ErrorDeCampo?, yaCargado: Boolean = false): String? = when {
    yaCargado -> stringResource(R.string.nutricion_cargar_error_codigo_repetido)
    error == null -> null
    error == ErrorDeCampo.NOMBRE_VACIO -> stringResource(R.string.nutricion_cargar_error_nombre)
    error == ErrorDeCampo.TEXTO_NO_PERMITIDO -> stringResource(R.string.nutricion_cargar_error_texto)
    error == ErrorDeCampo.CODIGO_INVALIDO -> stringResource(R.string.nutricion_cargar_error_codigo)
    else -> stringResource(R.string.nutricion_cargar_error_valor)
}

@Composable
private fun CampoDeTexto(
    state: CargarAlimentoUiState,
    campo: CampoDeAlimento,
    etiqueta: Int,
    focos: Map<CampoDeAlimento, FocusRequester>,
    onCampoChange: (CampoDeAlimento, String) -> Unit,
    onCampoSalio: (CampoDeAlimento) -> Unit,
    teclado: KeyboardType = KeyboardType.Text,
) {
    var tuvoFoco by remember { mutableStateOf(false) }
    GlassTextField(
        value = state.formulario.de(campo),
        onValueChange = { onCampoChange(campo, it) },
        label = stringResource(etiqueta),
        errorMessage = mensajeDe(state.errorVisible(campo), yaCargado = campo == CampoDeAlimento.CODIGO && state.codigoYaCargado),
        keyboardType = teclado,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focos.getValue(campo))
            .onFocusChanged {
                if (it.hasFocus) tuvoFoco = true else if (tuvoFoco) onCampoSalio(campo)
            },
    )
}

@Composable
private fun CampoNumerico(
    state: CargarAlimentoUiState,
    campo: CampoDeAlimento,
    etiqueta: Int,
    descripcion: Int,
    focos: Map<CampoDeAlimento, FocusRequester>,
    onCampoChange: (CampoDeAlimento, String) -> Unit,
    onCampoSalio: (CampoDeAlimento) -> Unit,
    ultimo: Boolean,
    modifier: Modifier,
) {
    var tuvoFoco by remember { mutableStateOf(false) }
    val siguiente = CampoDeAlimento.entries.getOrNull(campo.ordinal + 1)?.let { focos.getValue(it) }
    GlassNumericField(
        value = state.formulario.de(campo),
        onValueChange = { onCampoChange(campo, it) },
        label = stringResource(etiqueta),
        modifier = modifier.onFocusChanged {
            if (it.hasFocus) tuvoFoco = true else if (tuvoFoco) onCampoSalio(campo)
        },
        keyboardType = KeyboardType.Decimal,
        onCard = false,
        // El último cierra el teclado; los demás pasan al campo que sigue (spec 7.7).
        onNext = if (ultimo) null else ({ siguiente?.requestFocus(); Unit }),
        focusRequester = focos.getValue(campo),
        placeholder = null,
        errorMessage = mensajeDe(state.errorVisible(campo)),
        accessibilityLabel = stringResource(descripcion),
    )
}

private val FOCOS_DE_EJEMPLO = CampoDeAlimento.entries.associateWith { FocusRequester() }

private fun formularioDeEjemplo() = FormularioDeAlimento("Galletitas de avena", "", "7790040123456", "450", "8", "70", "")

@Preview(name = "Carga manual", widthDp = 360, heightDp = 780)
@Composable
private fun CargarAlimentoPreview() {
    GlasserTheme {
        CargarAlimentoContent(
            state = CargarAlimentoUiState(formularioDeEjemplo(), intentoDeGuardar = true),
            focos = FOCOS_DE_EJEMPLO,
            onAtras = {}, onDescartar = {}, onCampoChange = { _, _ -> }, onCampoSalio = {},
            onGuardar = {}, onUsarElQueYaCargaste = {}, onSeguirEditando = {},
        )
    }
}

@Preview(name = "Carga manual - fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun CargarAlimentoFuenteGrandePreview() {
    GlasserTheme {
        CargarAlimentoContent(
            state = CargarAlimentoUiState(formularioDeEjemplo(), codigoYaCargado = true),
            focos = FOCOS_DE_EJEMPLO,
            onAtras = {}, onDescartar = {}, onCampoChange = { _, _ -> }, onCampoSalio = {},
            onGuardar = {}, onUsarElQueYaCargaste = {}, onSeguirEditando = {},
        )
    }
}
