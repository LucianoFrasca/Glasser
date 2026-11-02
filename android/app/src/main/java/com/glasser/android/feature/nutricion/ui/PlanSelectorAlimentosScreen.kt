package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.delay

/** Espera antes de que TalkBack lea la cantidad de resultados, para no leer una por letra (spec 6.6). */
private const val ANTIRREBOTE_DE_LA_CANTIDAD_MS = 1_000L

/**
 * Pantalla D del constructor: el selector de alimentos del catálogo (spec 6). Solo en línea. Elegir un alimento abre la
 * hoja de parámetros sobre esta misma pantalla, así la búsqueda conserva su texto y su scroll; al agregarlo, [onAgregado]
 * vuelve a los alimentos de la comida.
 */
@Composable
fun PlanSelectorAlimentosScreen(
    onVolver: () -> Unit,
    onAgregado: () -> Unit,
    constructorViewModel: ConstructorPlanViewModel,
    viewModel: SelectorAlimentosPlanViewModel,
) {
    val constructor by constructorViewModel.uiState.collectAsStateWithLifecycle()
    val busqueda by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val focosDeResultados = remember { mutableMapOf<String, FocusRequester>() }

    AvisosDelPlan(constructorViewModel.eventos, snackbarHostState, constructorViewModel::deshacer)

    PlanSelectorAlimentosContent(
        busqueda = busqueda,
        constructor = constructor,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onTextoChange = viewModel::onTextoChange,
        onLimpiar = viewModel::onLimpiar,
        onBuscar = viewModel::buscarAhora,
        onVerMas = viewModel::onVerMas,
        onReintentar = viewModel::reintentar,
        onElegir = { alimento -> constructorViewModel.elegirAlimento(alimento) },
        onPorcionElegida = constructorViewModel::onPorcionElegida,
        onAlternarPorciones = constructorViewModel::alternarEleccionDePorcion,
        onCantidadChange = constructorViewModel::onCantidadChange,
        onCantidadPaso = constructorViewModel::onCantidadPaso,
        onConfirmarFormulario = {
            if (constructorViewModel.confirmarFormulario()) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onAgregado()
            }
        },
        onCerrarFormulario = constructorViewModel::cerrarFormulario,
        focosDeResultados = focosDeResultados,
    )
}

@Composable
fun PlanSelectorAlimentosContent(
    busqueda: SelectorAlimentosPlanUiState,
    constructor: ConstructorPlanUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onTextoChange: (String) -> Unit,
    onLimpiar: () -> Unit,
    onBuscar: () -> Unit,
    onVerMas: () -> Unit,
    onReintentar: () -> Unit,
    onElegir: (Alimento) -> Unit,
    onPorcionElegida: (String) -> Unit,
    onAlternarPorciones: () -> Unit,
    onCantidadChange: (String) -> Unit,
    onCantidadPaso: (Double) -> Unit,
    onConfirmarFormulario: () -> Unit,
    onCerrarFormulario: () -> Unit,
    focosDeResultados: MutableMap<String, FocusRequester> = remember { mutableMapOf() },
) {
    val foco = LocalFocusManager.current
    val nombreDeLaComida = constructor.comida?.nombreLimpio.orEmpty()
    val titulo = if (nombreDeLaComida.isEmpty()) {
        stringResource(R.string.plan_selector_titulo_sin_comida)
    } else {
        stringResource(R.string.plan_selector_titulo, nombreDeLaComida)
    }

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
        scrollable = false,
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
            GlassTextField(
                value = busqueda.texto,
                onValueChange = onTextoChange,
                label = stringResource(R.string.plan_selector_etiqueta),
                hint = stringResource(R.string.plan_selector_hint),
                leadingIcon = R.drawable.ic_search,
                imeAction = ImeAction.Search,
                onDone = {
                    onBuscar()
                    foco.clearFocus()
                },
                modifier = Modifier.weight(1f),
            )
            if (busqueda.texto.isNotEmpty()) {
                GlassIconButton(
                    icon = R.drawable.ic_close,
                    contentDescription = stringResource(R.string.plan_selector_borrar_cd),
                    onClick = onLimpiar,
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.m))
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            contenidoDeLaBusqueda(busqueda, focosDeResultados, onElegir, onVerMas, onReintentar, onLimpiar)
        }
    }

    // La hoja de un alimento nuevo vive acá; la de editar uno ya agregado, en los alimentos de la comida.
    constructor.formulario?.takeIf { !it.esEdicion }?.let { formulario ->
        ParametrosAlimentoSheet(
            formulario = formulario,
            onPorcionElegida = onPorcionElegida,
            onAlternarPorciones = onAlternarPorciones,
            onCantidadChange = onCantidadChange,
            onCantidadPaso = onCantidadPaso,
            onConfirmar = onConfirmarFormulario,
            onQuitar = {},
            onCerrar = onCerrarFormulario,
            devolverFoco = formulario.alimento?.let { focosDeResultados[it.id] },
        )
    }
}

private fun LazyListScope.contenidoDeLaBusqueda(
    busqueda: SelectorAlimentosPlanUiState,
    focos: MutableMap<String, FocusRequester>,
    onElegir: (Alimento) -> Unit,
    onVerMas: () -> Unit,
    onReintentar: () -> Unit,
    onLimpiar: () -> Unit,
) {
    if (!busqueda.hayBusqueda) {
        item(key = "inicial") {
            Text(
                text = stringResource(R.string.plan_selector_inicial),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
        }
        return
    }
    if (busqueda.buscando && busqueda.resultados.isEmpty()) {
        item(key = "cargando") { CargandoConTexto(stringResource(R.string.plan_selector_buscando)) }
    }
    if (busqueda.resultados.isNotEmpty()) {
        item(key = "titulo") { TituloDeResultados(busqueda.resultados.size) }
    }
    if (busqueda.buscando && busqueda.resultados.isNotEmpty()) {
        item(key = "buscando") { BuscandoSobreResultados() }
    }
    busqueda.error?.let { error ->
        item(key = "error") {
            ErrorDeLaBusqueda(error, onReintentar)
        }
    }
    items(busqueda.resultados, key = { "resultado-${it.id}" }) { FilaDeAlimentoDelCatalogo(it, remember(it.id) { focos.getOrPut(it.id) { FocusRequester() } }, onElegir) }
    if (busqueda.sinResultados) {
        item(key = "sin-resultados") { SinResultados(onLimpiar) }
    }
    if (busqueda.hayMas && !busqueda.buscando && busqueda.error == null) {
        item(key = "ver-mas") {
            GlassTextButton(
                text = stringResource(if (busqueda.cargandoMas) R.string.plan_selector_cargando_mas else R.string.plan_selector_ver_mas),
                onClick = onVerMas,
                enabled = !busqueda.cargandoMas,
            )
        }
    }
}

/** "Resultados", con la cantidad como región `Polite` que espera [ANTIRREBOTE_DE_LA_CANTIDAD_MS] (spec 6.6). */
@Composable
private fun TituloDeResultados(cantidad: Int) {
    val hablado = pluralStringResource(R.plurals.plan_selector_resultados_cd, cantidad, cantidad)
    var anunciado by remember { mutableStateOf(hablado) }
    LaunchedEffect(hablado) {
        delay(ANTIRREBOTE_DE_LA_CANTIDAD_MS)
        anunciado = hablado
    }
    Text(
        text = stringResource(R.string.plan_selector_resultados),
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
            contentDescription = anunciado
        },
    )
}

/** Mientras llegan los resultados nuevos, los anteriores siguen a la vista (spec 6.3). */
@Composable
private fun BuscandoSobreResultados() {
    Column(modifier = Modifier.clearAndSetSemantics {}) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.plan_selector_buscando),
            style = MaterialTheme.typography.bodySmall,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun ErrorDeLaBusqueda(error: ErrorDeBusqueda, onReintentar: () -> Unit) {
    Column {
        GlassErrorBanner(
            message = stringResource(
                if (error == ErrorDeBusqueda.SinConexion) R.string.plan_selector_sin_conexion else R.string.plan_selector_error,
            ),
            modifier = Modifier.fillMaxWidth(),
            assertive = true,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        GlassTextButton(text = stringResource(R.string.plan_selector_reintentar), onClick = onReintentar)
    }
}

@Composable
private fun SinResultados(onLimpiar: () -> Unit) {
    val colors = GlasserTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.plan_selector_sin_resultados_titulo),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.plan_selector_sin_resultados_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        GlassTextButton(text = stringResource(R.string.plan_selector_borrar_busqueda), onClick = onLimpiar)
    }
}

/** Un alimento del catálogo: nombre, marca, su porción base y sus macros. Toda la fila es un foco y un toque (spec 6.6). */
@Composable
private fun FilaDeAlimentoDelCatalogo(alimento: Alimento, foco: FocusRequester, onElegir: (Alimento) -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val porcion = alimento.porcionBase
    val hablado = listOfNotNull(
        alimento.nombre,
        alimento.marca,
        porcion?.let { resources.getString(R.string.nutricion_buscar_por_porcion_hablado, it.descripcion) },
        porcion?.let { resources.macrosDelPlanHablados(it.macros) },
    ).joinToString(", ")

    GlassCard(
        onClick = { onElegir(alimento) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .focusRequester(foco)
            .semantics { contentDescription = hablado },
    ) {
        Text(text = alimento.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        if (alimento.marca != null) {
            Text(text = alimento.marca, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (porcion != null) {
            Text(
                text = stringResource(R.string.plan_selector_fila_detalle, porcion.descripcion, resources.macrosDelPlan(porcion.macros)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

private fun alimentoDeEjemplo(id: String, nombre: String) = Alimento(
    id = id,
    nombre = nombre,
    marca = null,
    codigoBarras = null,
    fuente = FuenteDeAlimento.GLOBAL,
    porciones = listOf(Porcion("p-$id", "Pote 200 g", 20_000, Macros(10_000, 1_000, 1_500, 0), base = true)),
)

@Composable
private fun PreviewDelSelector(busqueda: SelectorAlimentosPlanUiState) {
    GlasserTheme {
        PlanSelectorAlimentosContent(
            busqueda = busqueda,
            constructor = ConstructorPlanUiState(),
            snackbarHostState = SnackbarHostState(),
            onVolver = {},
            onTextoChange = {},
            onLimpiar = {},
            onBuscar = {},
            onVerMas = {},
            onReintentar = {},
            onElegir = {},
            onPorcionElegida = {},
            onAlternarPorciones = {},
            onCantidadChange = {},
            onCantidadPaso = {},
            onConfirmarFormulario = {},
            onCerrarFormulario = {},
        )
    }
}

@Preview(name = "Selector - resultados", widthDp = 360, heightDp = 640)
@Composable
private fun SelectorResultadosPreview() = PreviewDelSelector(
    SelectorAlimentosPlanUiState(texto = "yogur", resultados = listOf(alimentoDeEjemplo("a1", "Yogur natural")), hayMas = true),
)

@Preview(name = "Selector - sin conexión, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun SelectorErrorPreview() = PreviewDelSelector(
    SelectorAlimentosPlanUiState(texto = "yogur", error = ErrorDeBusqueda.SinConexion),
)
