package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.delay

/** Espera antes de que TalkBack lea la cantidad de resultados, para no leer una por letra (spec 5.9). */
private const val ANTIRREBOTE_DE_LA_CANTIDAD_MS = 1_000L

/**
 * Pantalla Búsqueda de alimentos (docs/diseno/nutricion.md 5). [onElegido] recibe el alimento tocado; [onEscanear] y
 * [onCargarAMano] abren el escáner y la Carga manual; [onAtras] vuelve a donde se abrió.
 */
@Composable
fun BuscarAlimentoScreen(
    onAtras: () -> Unit,
    onElegido: (Alimento) -> Unit,
    onEscanear: () -> Unit,
    onCargarAMano: () -> Unit,
    viewModel: BuscarAlimentoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BuscarAlimentoContent(
        state = state,
        onAtras = onAtras,
        onTextoChange = viewModel::onTextoChange,
        onLimpiar = viewModel::onLimpiar,
        onElegir = onElegido,
        onVerMas = viewModel::onVerMas,
        onEscanear = onEscanear,
        onCargarAMano = onCargarAMano,
    )
}

@Composable
fun BuscarAlimentoContent(
    state: BuscarAlimentoUiState,
    onAtras: () -> Unit,
    onTextoChange: (String) -> Unit,
    onLimpiar: () -> Unit,
    onElegir: (Alimento) -> Unit,
    onVerMas: () -> Unit,
    onEscanear: () -> Unit,
    onCargarAMano: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.nutricion_buscar_titulo),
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
                    text = stringResource(R.string.nutricion_buscar_escanear),
                    onClick = onEscanear,
                    icon = R.drawable.ic_scan_barcode,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        scrollable = false,
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
            GlassTextField(
                value = state.texto,
                onValueChange = onTextoChange,
                label = stringResource(R.string.nutricion_buscar_etiqueta),
                hint = stringResource(R.string.nutricion_buscar_hint),
                leadingIcon = R.drawable.ic_search,
                // El resultado se actualiza al escribir: no hay nada que confirmar con el teclado (spec 5.7).
                imeAction = ImeAction.Done,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(foco),
            )
            if (state.texto.isNotEmpty()) {
                GlassIconButton(
                    icon = R.drawable.ic_close,
                    contentDescription = stringResource(R.string.nutricion_buscar_borrar_cd),
                    onClick = onLimpiar,
                )
            }
        }
        if (state.sinConexion) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.nutricion_buscar_sin_conexion),
                style = MaterialTheme.typography.bodySmall,
                color = GlasserTheme.colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            if (state.buscando) {
                resultados(state, onElegir, onVerMas)
            } else {
                sugeridos(state, onElegir)
            }
            item(key = "carga-manual") { CargaManual(onCargarAMano) }
        }
    }
}

private fun LazyListScope.sugeridos(state: BuscarAlimentoUiState, onElegir: (Alimento) -> Unit) {
    if (state.sinSugerencias) {
        item(key = "sin-sugerencias") {
            Text(
                text = stringResource(R.string.nutricion_buscar_inicial),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
        }
    }
    seccion("plan", R.string.nutricion_buscar_de_tu_plan, state.deTuPlan, onElegir)
    seccion("usados", R.string.nutricion_buscar_usados_antes, state.usadosAntes, onElegir)
}

private fun LazyListScope.seccion(clave: String, titulo: Int, alimentos: List<Alimento>, onElegir: (Alimento) -> Unit) {
    if (alimentos.isEmpty()) return
    item(key = "titulo-$clave") { TituloDeSeccion(stringResource(titulo)) }
    items(alimentos, key = { "$clave-${it.id}" }) { FilaDeAlimento(it, onElegir) }
}

private fun LazyListScope.resultados(state: BuscarAlimentoUiState, onElegir: (Alimento) -> Unit, onVerMas: () -> Unit) {
    item(key = "titulo-resultados") { TituloDeResultados(state.resultados.size) }
    if (state.buscandoEnLinea) {
        item(key = "buscando") { BuscandoEnLinea() }
    }
    if (state.errorEnLinea) {
        item(key = "error") { GlassErrorBanner(message = stringResource(R.string.nutricion_buscar_error_en_linea)) }
    }
    items(state.resultados, key = { "resultado-${it.id}" }) { FilaDeAlimento(it, onElegir) }
    if (state.sinResultados) {
        item(key = "sin-resultados") { SinResultados(state.texto.trim()) }
    }
    if (state.hayMas) {
        item(key = "ver-mas") {
            GlassPrimaryButton(
                text = stringResource(R.string.nutricion_buscar_ver_mas),
                onClick = onVerMas,
                loading = state.cargandoMas,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TituloDeSeccion(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
}

/** "Resultados", con la cantidad como región `Polite` que espera [ANTIRREBOTE_DE_LA_CANTIDAD_MS] (spec 5.9). */
@Composable
private fun TituloDeResultados(cantidad: Int) {
    val hablado = pluralStringResource(R.plurals.nutricion_buscar_resultados_cd, cantidad, cantidad)
    var anunciado by remember { mutableStateOf(hablado) }
    LaunchedEffect(hablado) {
        delay(ANTIRREBOTE_DE_LA_CANTIDAD_MS)
        anunciado = hablado
    }
    Text(
        text = stringResource(R.string.nutricion_buscar_resultados),
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
            contentDescription = anunciado
        },
    )
}

/** La búsqueda en línea suma sin tapar lo local (spec 5.6); no se anuncia por TalkBack. */
@Composable
private fun BuscandoEnLinea() {
    Column(modifier = Modifier.clearAndSetSemantics {}) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.nutricion_buscar_buscando),
            style = MaterialTheme.typography.bodySmall,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun SinResultados(texto: String) {
    val colors = GlasserTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.nutricion_buscar_sin_resultados_titulo, texto),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.nutricion_buscar_sin_resultados_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

/** "¿No lo encontrás? Cargalo a mano": al final de la lista, lejos del pulgar (spec 5.3). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CargaManual(onCargarAMano: () -> Unit) {
    FlowRow(
        verticalArrangement = Arrangement.Center,
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = GlassSpacing.s),
    ) {
        Text(
            text = stringResource(R.string.nutricion_buscar_no_lo_encontras),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
        GlassTextButton(
            text = stringResource(R.string.nutricion_buscar_cargalo_a_mano),
            onClick = onCargarAMano,
            tone = GlassTextButtonTone.Accent,
        )
    }
}

/** Un alimento: nombre, marca y porción, y sus macros. Toda la fila es un solo foco y un solo toque (spec 5.9). */
@Composable
private fun FilaDeAlimento(alimento: Alimento, onElegir: (Alimento) -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val porcion = alimento.porcionBase
    val detalle = porcion?.let { detalleDeLaPorcion(alimento, it) }
    val macros = porcion?.macros
    val hablado = listOfNotNull(
        alimento.nombre,
        alimento.marca,
        porcion?.let { resources.getString(R.string.nutricion_buscar_por_porcion_hablado, it.descripcion) },
        macros?.let { resources.macrosHablados(it) },
    ).joinToString(", ")

    GlassCard(
        onClick = { onElegir(alimento) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics { contentDescription = hablado },
    ) {
        Text(text = alimento.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        if (detalle != null) {
            Text(text = detalle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (macros != null) {
            Text(text = resources.macrosEnLinea(macros), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
    }
}

@Composable
private fun detalleDeLaPorcion(alimento: Alimento, porcion: Porcion): String =
    if (alimento.marca != null) {
        stringResource(R.string.nutricion_buscar_marca_porcion, alimento.marca, porcion.descripcion)
    } else {
        stringResource(R.string.nutricion_buscar_porcion, porcion.descripcion)
    }

private fun alimentoDeEjemplo(id: String, nombre: String, marca: String?) = Alimento(
    id = id,
    nombre = nombre,
    marca = marca,
    codigoBarras = null,
    fuente = FuenteDeAlimento.GLOBAL,
    porciones = listOf(Porcion("p-$id", "100 g", 10_000, Macros(22_000, 1_800, 1_400, 1_100), base = true)),
)

@Composable
private fun PreviewDeBuscar(state: BuscarAlimentoUiState) {
    GlasserTheme {
        BuscarAlimentoContent(
            state = state,
            onAtras = {},
            onTextoChange = {},
            onLimpiar = {},
            onElegir = {},
            onVerMas = {},
            onEscanear = {},
            onCargarAMano = {},
        )
    }
}

@Preview(name = "Buscar - sugeridos", widthDp = 360, heightDp = 720)
@Composable
private fun BuscarSugeridosPreview() = PreviewDeBuscar(
    BuscarAlimentoUiState(
        deTuPlan = listOf(alimentoDeEjemplo("a-1", "Pechuga de pollo", null)),
        usadosAntes = listOf(alimentoDeEjemplo("a-2", "Banana", "Granja del Sol")),
    ),
)

@Preview(name = "Buscar - resultados en línea", widthDp = 360, heightDp = 720)
@Composable
private fun BuscarResultadosPreview() = PreviewDeBuscar(
    BuscarAlimentoUiState(
        texto = "mila",
        resultados = listOf(alimentoDeEjemplo("a-3", "Milanesa de pollo", "Granja del Sol")),
        buscandoEnLinea = true,
        hayMas = true,
    ),
)

@Preview(name = "Buscar - sin conexión y sin resultados, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun BuscarSinResultadosPreview() = PreviewDeBuscar(BuscarAlimentoUiState(texto = "zzz", sinConexion = true))
