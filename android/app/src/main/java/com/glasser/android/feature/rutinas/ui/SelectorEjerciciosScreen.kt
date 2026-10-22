package com.glasser.android.feature.rutinas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import androidx.compose.ui.text.input.ImeAction

/** Desde esta escala de fuente el buscador y los chips scrollean con la lista para dejarle lugar. */
private const val ESCALA_FILTROS_EN_LISTA = 1.5f

/**
 * Pantalla C del constructor: elegir un ejercicio del catálogo para el día abierto. Al abrirse
 * refresca el catálogo; [onEjercicioElegido] navega al formulario de parámetros, que el
 * [ConstructorRutinaViewModel] deja armado con el ejercicio elegido.
 */
@Composable
fun SelectorEjerciciosScreen(
    onVolver: () -> Unit,
    onEjercicioElegido: () -> Unit,
    constructorViewModel: ConstructorRutinaViewModel,
    viewModel: SelectorEjerciciosViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val constructor by constructorViewModel.uiState.collectAsStateWithLifecycle()
    var sincronizado by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!sincronizado) {
            sincronizado = true
            viewModel.sincronizar()
        }
    }
    // Sin día abierto (por ejemplo, al restaurar la pantalla sin borrador) no hay a dónde agregar.
    LaunchedEffect(constructor.dia == null) { if (constructor.dia == null) onVolver() }

    val posicionDia = (constructor.diaActual ?: 0) + 1
    SelectorEjerciciosContent(
        state = state,
        tituloDia = etiquetaDia(posicionDia, constructor.dia?.nombre.orEmpty()),
        idsEnElDia = constructor.dia?.ejercicios?.map { it.ejercicio.id }.orEmpty().toSet(),
        onVolver = onVolver,
        onTextoChange = viewModel::onTextoChange,
        onGrupoChange = viewModel::onGrupoChange,
        onLimpiarFiltros = viewModel::limpiarFiltros,
        onReintentar = viewModel::sincronizar,
        onEjercicioClick = { ejercicio -> if (constructorViewModel.elegirEjercicio(ejercicio)) onEjercicioElegido() },
    )
}

@Composable
fun SelectorEjerciciosContent(
    state: SelectorEjerciciosUiState,
    tituloDia: String?,
    idsEnElDia: Set<String>,
    onVolver: () -> Unit,
    onTextoChange: (String) -> Unit,
    onGrupoChange: (String?) -> Unit,
    onLimpiarFiltros: () -> Unit,
    onReintentar: () -> Unit,
    onEjercicioClick: (Ejercicio) -> Unit,
) {
    val colors = GlasserTheme.colors
    val vista = state.vista
    val muestraFiltros = vista == VistaSelector.Lista || vista == VistaSelector.SinResultados
    val filtrosEnLista = LocalDensity.current.fontScale >= ESCALA_FILTROS_EN_LISTA
    val titulo = if (tituloDia != null) {
        stringResource(R.string.rutinas_selector_titulo_dia, tituloDia)
    } else {
        stringResource(R.string.rutinas_selector_titulo)
    }
    val cantidad = state.ejercicios?.size ?: 0
    val anuncio = if (vista == VistaSelector.Lista) {
        pluralStringResource(R.plurals.rutinas_selector_resultados_anuncio, cantidad, cantidad)
    } else {
        ""
    }

    GlassScreen(
        scrollable = false,
        topBar = {
            GlassTopBar(
                title = titulo,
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
        if (muestraFiltros && !filtrosEnLista) {
            Filtros(state, onTextoChange, onGrupoChange)
            Spacer(Modifier.height(GlassSpacing.m))
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    stateDescription = anuncio
                },
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            if (muestraFiltros && filtrosEnLista) {
                item(key = "filtros") {
                    Column { Filtros(state, onTextoChange, onGrupoChange) }
                }
            }
            if (state.errorSincro != null && state.hayCopiaLocal == true) {
                item(key = "aviso") {
                    val mensaje = if (state.errorSincro is ErrorDeCatalogo.SinConexion) {
                        R.string.rutinas_selector_aviso_sin_conexion
                    } else {
                        R.string.rutinas_selector_aviso_error
                    }
                    GlassErrorBanner(message = stringResource(mensaje), modifier = Modifier.fillMaxWidth())
                }
            }
            when (vista) {
                VistaSelector.Cargando -> item(key = "cargando") {
                    CargandoConTexto(stringResource(R.string.rutinas_selector_cargando))
                }
                VistaSelector.CatalogoVacio -> item(key = "catalogo-vacio") {
                    Mensaje(
                        titulo = stringResource(R.string.rutinas_selector_catalogo_vacio_titulo),
                        cuerpo = stringResource(R.string.rutinas_selector_catalogo_vacio_cuerpo),
                    )
                }
                VistaSelector.Error -> item(key = "error") {
                    val mensaje = if (state.errorSincro is ErrorDeCatalogo.SinConexion) {
                        R.string.rutinas_selector_sin_conexion
                    } else {
                        R.string.rutinas_selector_error
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        GlassErrorBanner(message = stringResource(mensaje), modifier = Modifier.fillMaxWidth())
                        GlassTextButton(
                            text = stringResource(R.string.rutinas_selector_reintentar),
                            onClick = onReintentar,
                        )
                    }
                }
                VistaSelector.SinResultados -> item(key = "sin-resultados") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Mensaje(
                            titulo = stringResource(R.string.rutinas_selector_sin_resultados_titulo),
                            cuerpo = stringResource(R.string.rutinas_selector_sin_resultados_cuerpo),
                        )
                        if (state.hayFiltros) {
                            GlassTextButton(
                                text = stringResource(R.string.rutinas_selector_limpiar),
                                onClick = onLimpiarFiltros,
                            )
                        }
                    }
                }
                VistaSelector.Lista -> items(state.ejercicios.orEmpty(), key = { it.id }) { ejercicio ->
                    EjercicioItem(
                        ejercicio = ejercicio,
                        yaEstaEnElDia = ejercicio.id in idsEnElDia,
                        onClick = { onEjercicioClick(ejercicio) },
                    )
                }
            }
            item(key = "pie") { Spacer(Modifier.height(GlassSpacing.xxl)) }
        }
    }
}

/** Buscador y chips de grupo muscular ("Todos" más los grupos del catálogo). */
@Composable
private fun Filtros(
    state: SelectorEjerciciosUiState,
    onTextoChange: (String) -> Unit,
    onGrupoChange: (String?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        verticalAlignment = Alignment.Bottom,
    ) {
        GlassTextField(
            value = state.texto,
            onValueChange = onTextoChange,
            label = stringResource(R.string.rutinas_selector_buscar),
            leadingIcon = R.drawable.ic_search,
            imeAction = ImeAction.Done,
            modifier = Modifier.weight(1f),
        )
        if (state.texto.isNotEmpty()) {
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.rutinas_selector_borrar_cd),
                onClick = { onTextoChange("") },
            )
        }
    }
    Spacer(Modifier.height(GlassSpacing.s))
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
    ) {
        GlassSelectionChip(
            text = stringResource(R.string.rutinas_selector_todos),
            selected = state.grupoSeleccionadoId == null,
            onClick = { onGrupoChange(null) },
        )
        state.grupos.forEach { grupo ->
            GlassSelectionChip(
                text = grupo.nombre,
                selected = state.grupoSeleccionadoId == grupo.id,
                onClick = { onGrupoChange(grupo.id) },
            )
        }
    }
}

@Composable
private fun Mensaje(titulo: String, cuerpo: String) {
    val colors = GlasserTheme.colors
    Column(modifier = Modifier.fillMaxWidth().padding(top = GlassSpacing.xxl)) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = cuerpo,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EjercicioItem(ejercicio: Ejercicio, yaEstaEnElDia: Boolean, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val grupo = ejercicio.grupoMuscular.nombre
    val descripcion = if (yaEstaEnElDia) {
        stringResource(R.string.rutinas_selector_item_ya_esta_cd, ejercicio.nombre, grupo)
    } else {
        stringResource(R.string.rutinas_selector_item_cd, ejercicio.nombre, grupo)
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = descripcion
                if (yaEstaEnElDia) disabled()
            },
        onClick = if (yaEstaEnElDia) null else onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = ejercicio.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                Text(text = grupo, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                if (yaEstaEnElDia) {
                    Spacer(Modifier.height(GlassSpacing.s))
                    GlassStatusChip(text = stringResource(R.string.rutinas_selector_ya_esta))
                }
            }
            if (!yaEstaEnElDia) {
                GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
            }
        }
    }
}

private val PECHO = GrupoMuscular("g1", "Pecho")
private val ESPALDA = GrupoMuscular("g2", "Espalda")

@Preview(name = "Selector — lista", widthDp = 360, heightDp = 640)
@Composable
private fun SelectorListaPreview() {
    GlasserTheme {
        SelectorEjerciciosContent(
            state = SelectorEjerciciosUiState(
                grupos = listOf(PECHO, ESPALDA),
                ejercicios = listOf(
                    Ejercicio("e1", "Press de banca plano con barra", PECHO),
                    Ejercicio("e2", "Press inclinado con mancuernas", PECHO),
                ),
                hayCopiaLocal = true,
            ),
            tituloDia = "Día 1",
            idsEnElDia = setOf("e2"),
            onVolver = {},
            onTextoChange = {},
            onGrupoChange = {},
            onLimpiarFiltros = {},
            onReintentar = {},
            onEjercicioClick = {},
        )
    }
}

@Preview(name = "Selector — sin conexión", widthDp = 360, heightDp = 640)
@Composable
private fun SelectorSinConexionPreview() {
    GlasserTheme {
        SelectorEjerciciosContent(
            state = SelectorEjerciciosUiState(
                ejercicios = emptyList(),
                hayCopiaLocal = false,
                sincronizoAlgunaVez = true,
                errorSincro = ErrorDeCatalogo.SinConexion(),
            ),
            tituloDia = "Día 1",
            idsEnElDia = emptySet(),
            onVolver = {},
            onTextoChange = {},
            onGrupoChange = {},
            onLimpiarFiltros = {},
            onReintentar = {},
            onEjercicioClick = {},
        )
    }
}
