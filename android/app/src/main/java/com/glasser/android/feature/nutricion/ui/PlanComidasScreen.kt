package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.ComidaBorrador
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.LimitesPlan
import com.glasser.android.feature.rutinas.ui.accionesDeAccesibilidad
import com.glasser.android.feature.rutinas.ui.rememberAvisoDeMovimiento
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Pantalla B del constructor: las comidas del día abierto (spec 5). Tocar una comida abre sus alimentos ([onAbrirComida]);
 * el lápiz edita solo el nombre. No hay red en esta pantalla: es el borrador local.
 */
@Composable
fun PlanComidasScreen(
    onVolver: () -> Unit,
    onAbrirComida: () -> Unit,
    viewModel: ConstructorPlanViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val avisarMovimiento = rememberAvisoDeMovimiento(LocalHapticFeedback.current)

    AvisosDelPlan(viewModel.eventos, snackbarHostState, viewModel::deshacer)
    // Si el día ya no está (por ejemplo, tras recuperar la pantalla), no hay nada que mostrar.
    LaunchedEffect(state.dia == null) { if (state.dia == null) onVolver() }

    PlanComidasContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onAgregarComida = { viewModel.agregarComida() },
        onAbrirComida = { clave ->
            viewModel.abrirComida(clave)
            onAbrirComida()
        },
        onEditarNombre = viewModel::editarNombre,
        onNombreChange = viewModel::onNombreChange,
        onTerminarNombre = viewModel::terminarNombre,
        onConfirmarNombre = {
            if (viewModel.confirmarNombre()) onAbrirComida()
        },
        onMoverComida = { clave, delta ->
            val comida = state.dia?.comidas?.firstOrNull { it.clave == clave }
            val posicion = viewModel.moverComida(clave, delta)
            if (comida != null && posicion != null) {
                avisarMovimiento(
                    resources.getString(
                        R.string.plan_comida_movida,
                        comida.nombreLimpio.ifEmpty { resources.getString(R.string.plan_comida_generica) },
                        posicion,
                        state.dia?.comidas?.size ?: 0,
                    ),
                )
            }
        },
        onQuitarComida = viewModel::quitarComida,
        onConfirmarQuitarComida = viewModel::confirmarQuitarComida,
        onCancelarQuitarComida = viewModel::cancelarQuitarComida,
    )
}

@Composable
fun PlanComidasContent(
    state: ConstructorPlanUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onAgregarComida: () -> Unit,
    onAbrirComida: (Long) -> Unit,
    onEditarNombre: (Long) -> Unit,
    onNombreChange: (String) -> Unit,
    onTerminarNombre: () -> Unit,
    onConfirmarNombre: () -> Unit,
    onMoverComida: (clave: Long, delta: Int) -> Unit,
    onQuitarComida: (Long) -> Unit,
    onConfirmarQuitarComida: () -> Unit,
    onCancelarQuitarComida: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dia = state.dia
    val titulo = dia?.let { resources.nombreDelDia(it.dia) } ?: stringResource(R.string.plan_dias_titulo_sin_nombre)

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
        if (dia != null) {
            val editable = !state.guardando
            val totales = dia.totales
            Text(
                text = stringResource(R.string.plan_dia_total, centesimasConMiles(totales.kcalCentesimas)),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                text = resources.proteinasCarbosGrasas(totales),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.m))

            if (dia.comidas.isEmpty()) {
                DiaSinComidas()
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                    dia.comidas.forEachIndexed { indice, comida ->
                        ComidaCard(
                            comida = comida,
                            posicion = indice + 1,
                            total = dia.comidas.size,
                            state = state,
                            editable = editable,
                            onAbrir = { onAbrirComida(comida.clave) },
                            onEditarNombre = { onEditarNombre(comida.clave) },
                            onNombreChange = onNombreChange,
                            onTerminarNombre = onTerminarNombre,
                            onConfirmarNombre = onConfirmarNombre,
                            onSubir = { onMoverComida(comida.clave, -1) },
                            onBajar = { onMoverComida(comida.clave, 1) },
                            onQuitar = { onQuitarComida(comida.clave) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(GlassSpacing.l))
            GlassPrimaryButton(
                text = stringResource(R.string.plan_comidas_agregar),
                onClick = onAgregarComida,
                enabled = state.puedeAgregarComida && editable,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!state.puedeAgregarComida) {
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = stringResource(R.string.plan_comidas_tope, LimitesPlan.COMIDAS_POR_DIA_MAX),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    val comidaPorQuitar = state.comidaPorQuitar?.let { clave -> dia?.comidas?.firstOrNull { it.clave == clave } }
    if (comidaPorQuitar != null) {
        val cantidad = comidaPorQuitar.alimentos.size
        val nombre = comidaPorQuitar.nombreLimpio
        GlassDialog(
            onDismiss = onCancelarQuitarComida,
            titulo = if (nombre.isEmpty()) {
                stringResource(R.string.plan_comida_quitar_titulo_sin_nombre)
            } else {
                stringResource(R.string.plan_comida_quitar_titulo, nombre)
            },
            contenido = {
                Text(
                    text = if (cantidad == 0) {
                        stringResource(R.string.plan_comida_quitar_cuerpo_vacia)
                    } else {
                        pluralStringResource(R.plurals.plan_comida_quitar_cuerpo, cantidad, cantidad)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.plan_cancelar), onClick = onCancelarQuitarComida)
                GlassDestructiveButton(
                    text = stringResource(R.string.plan_comida_quitar_confirmar),
                    onClick = onConfirmarQuitarComida,
                    modifier = Modifier,
                )
            },
        )
    }
}

/** Estado 13: cero comidas es válido y se explica (spec 5.6). */
@Composable
private fun DiaSinComidas() {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.l))
    Text(
        text = stringResource(R.string.plan_comidas_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = stringResource(R.string.plan_comidas_vacio_cuerpo),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ComidaCard(
    comida: ComidaBorrador,
    posicion: Int,
    total: Int,
    state: ConstructorPlanUiState,
    editable: Boolean,
    onAbrir: () -> Unit,
    onEditarNombre: () -> Unit,
    onNombreChange: (String) -> Unit,
    onTerminarNombre: () -> Unit,
    onConfirmarNombre: () -> Unit,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val nombre = comida.nombreLimpio.ifEmpty { stringResource(R.string.plan_comida_sin_nombre) }
    val motivos = state.motivosDeComida(comida.clave)
    val marcada = comida.clave in state.comidasConProblema
    val editandoNombre = state.comidaEnNombre == comida.clave

    val descSubir = stringResource(R.string.plan_comida_subir_cd, nombre)
    val descBajar = stringResource(R.string.plan_comida_bajar_cd, nombre)
    val descQuitar = stringResource(R.string.plan_comida_quitar_cd, nombre)
    val descEditar = stringResource(R.string.plan_comida_editar_nombre_cd, nombre)
    val textosDeMotivos = motivos.map { resources.getString(it.texto()) }
    val descripcion = buildString {
        append(resources.getString(R.string.plan_comida_cd, nombre, posicion, total, resources.macrosDelPlanHablados(comida.totales)))
        comida.alimentos.forEach { append(". ").append(resources.alimentoDelPlanHablado(it)) }
        if (marcada) append(". ").append(resources.getString(R.string.plan_comida_incompleta_hablado)).append(" ").append(textosDeMotivos.joinToString(", "))
        append(". ").append(resources.getString(R.string.plan_comida_abrir_alimentos))
    }
    val acciones = accionesDeAccesibilidad(
        descSubir, descBajar, descQuitar, posicion > 1, posicion < total, onSubir, onBajar, onQuitar, puedeQuitar = editable,
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                // Descripcion larga solo si la tarjeta se puede tocar: en edicion o deshabilitada se leen sus partes.
                if (editable && !editandoNombre) {
                    contentDescription = descripcion
                    customActions = acciones
                }
            },
        onClick = onAbrir,
        enabled = editable && !editandoNombre,
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            Column(modifier = Modifier.weight(1f)) {
                if (editandoNombre) {
                    CampoDeNombre(comida, motivos, state.nombreTocado, onNombreChange, onTerminarNombre, onConfirmarNombre)
                } else {
                    Text(
                        text = stringResource(R.string.plan_comida_titulo, posicion, nombre),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                }
            }
            if (!editandoNombre) {
                GlassIconButton(
                    icon = R.drawable.ic_edit,
                    contentDescription = descEditar,
                    onClick = onEditarNombre,
                    enabled = editable,
                )
                GlassIcon(
                    icon = R.drawable.ic_chevron_right,
                    tint = colors.textSecondary,
                    size = 24.dp,
                    modifier = Modifier.padding(top = GlassSpacing.m),
                )
            }
        }
        Text(
            text = resources.macrosDelPlan(comida.totales),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
        comida.alimentos.forEach { alimento ->
            Text(
                text = resources.alimentoDelPlan(alimento),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        if (marcada && !editandoNombre) {
            Spacer(Modifier.height(GlassSpacing.s))
            GlassStatusChip(
                text = stringResource(R.string.plan_comida_completar),
                tone = GlassStatusTone.Info,
                icon = R.drawable.ic_alert,
            )
            textosDeMotivos.forEach { texto ->
                Text(text = texto, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(GlassSpacing.s))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            GlassIconButton(icon = R.drawable.ic_arrow_up, contentDescription = descSubir, onClick = onSubir, enabled = editable && posicion > 1)
            GlassIconButton(icon = R.drawable.ic_arrow_down, contentDescription = descBajar, onClick = onBajar, enabled = editable && posicion < total)
            GlassIconButton(icon = R.drawable.ic_trash, contentDescription = descQuitar, onClick = onQuitar, enabled = editable)
        }
    }
}

/**
 * El nombre en edición (frame 10): con el foco apenas aparece, se confirma con `Done` o al salir del campo, y explica en
 * el campo lo que está mal. "Falta el nombre" recién se muestra cuando se escribió algo: la comida nace sin nombre.
 */
@Composable
private fun CampoDeNombre(
    comida: ComidaBorrador,
    motivos: List<MotivoDeComida>,
    nombreTocado: Boolean,
    onNombreChange: (String) -> Unit,
    onTerminar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    var tuvoFoco by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val error = when {
        MotivoDeComida.NOMBRE_REPETIDO in motivos -> R.string.plan_nombre_error_repetido
        MotivoDeComida.NOMBRE_NO_PERMITIDO in motivos -> R.string.plan_nombre_error_no_permitido
        MotivoDeComida.SIN_NOMBRE in motivos && nombreTocado -> R.string.plan_nombre_error_vacio
        else -> null
    }
    GlassTextField(
        value = comida.nombre,
        onValueChange = onNombreChange,
        label = stringResource(R.string.plan_nombre_etiqueta),
        hint = stringResource(R.string.plan_nombre_hint),
        errorMessage = error?.let { stringResource(it) },
        imeAction = ImeAction.Done,
        onDone = onConfirmar,
        assertiveError = true,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco)
            .onFocusChanged { estado ->
                if (estado.hasFocus) tuvoFoco = true else if (tuvoFoco) onTerminar()
            },
    )
}

/** El texto de [MotivoDeComida] bajo la comida marcada (estado 29). */
private fun MotivoDeComida.texto(): Int = when (this) {
    MotivoDeComida.SIN_NOMBRE -> R.string.plan_motivo_sin_nombre
    MotivoDeComida.NOMBRE_LARGO -> R.string.plan_nombre_error_vacio
    MotivoDeComida.NOMBRE_NO_PERMITIDO -> R.string.plan_nombre_error_no_permitido
    MotivoDeComida.NOMBRE_REPETIDO -> R.string.plan_nombre_error_repetido
    MotivoDeComida.SIN_ALIMENTOS -> R.string.plan_motivo_sin_alimentos
    MotivoDeComida.ALIMENTO_REPETIDO -> R.string.plan_motivo_alimento_repetido
    MotivoDeComida.REVISAR_ALIMENTOS -> R.string.plan_motivo_revisar_alimentos
}

@Composable
private fun PreviewDeComidas(state: ConstructorPlanUiState) {
    GlasserTheme {
        PlanComidasContent(
            state = state,
            snackbarHostState = SnackbarHostState(),
            onVolver = {},
            onAgregarComida = {},
            onAbrirComida = {},
            onEditarNombre = {},
            onNombreChange = {},
            onTerminarNombre = {},
            onConfirmarNombre = {},
            onMoverComida = { _, _ -> },
            onQuitarComida = {},
            onConfirmarQuitarComida = {},
            onCancelarQuitarComida = {},
        )
    }
}

private fun borradorConComidas(): BorradorPlan = BorradorPlan()
    .agregarDia(DiaDeLaSemana.LUNES)
    .agregarComida(DiaDeLaSemana.LUNES, "Desayuno")
    .agregarComida(DiaDeLaSemana.LUNES)

@Preview(name = "Comidas - con una incompleta", widthDp = 360, heightDp = 640)
@Composable
private fun PlanComidasPreview() {
    PreviewDeComidas(
        ConstructorPlanUiState(
            precarga = PrecargaPlan.Lista,
            borrador = borradorConComidas(),
            diaActual = DiaDeLaSemana.LUNES,
        ),
    )
}

@Preview(name = "Comidas - día vacío", widthDp = 360, heightDp = 640)
@Composable
private fun PlanComidasVacioPreview() {
    PreviewDeComidas(
        ConstructorPlanUiState(
            precarga = PrecargaPlan.Lista,
            borrador = BorradorPlan().agregarDia(DiaDeLaSemana.MIERCOLES),
            diaActual = DiaDeLaSemana.MIERCOLES,
        ),
    )
}

@Preview(name = "Comidas - fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun PlanComidasFuenteGrandePreview() {
    PreviewDeComidas(
        ConstructorPlanUiState(
            precarga = PrecargaPlan.Lista,
            borrador = borradorConComidas(),
            diaActual = DiaDeLaSemana.LUNES,
        ),
    )
}
