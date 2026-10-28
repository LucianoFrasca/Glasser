package com.glasser.android.feature.entrenamiento.ui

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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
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
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.launch

/** Desde esta escala de fuente el contexto, el buscador y los chips scrollean con la lista para dejarle lugar. */
private const val ESCALA_FILTROS_EN_LISTA = 1.5f

/**
 * Pantalla G: elegir un ejercicio del catálogo para cambiar uno planificado ([ejercicioRutinaId]) o, sin él, para
 * sumar un extra (spec 13.2). [onCambiado] vuelve a Sesión con el cambio hecho; [onElegidoParaAgregar] abre
 * Registrar serie del ejercicio elegido; [onVolver] sale sin cambios.
 */
@Composable
fun SelectorDeEjercicioScreen(
    ejercicioRutinaId: String?,
    onVolver: () -> Unit,
    onCambiado: (ejercicioRutinaId: String, nombreAnterior: String, nombreNuevo: String) -> Unit,
    onElegidoParaAgregar: (ejercicioId: String) -> Unit,
    viewModel: SelectorDeEjercicioViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val haptic = LocalHapticFeedback.current
    val alCambiar by rememberUpdatedState(onCambiado)
    val alElegirParaAgregar by rememberUpdatedState(onElegidoParaAgregar)

    // Se busca en medio del entrenamiento: la pantalla no se apaga mientras tanto (como Sesión y Registrar serie).
    MantenerPantallaEncendida()
    LaunchedEffect(viewModel, ejercicioRutinaId) {
        viewModel.abrir(
            if (ejercicioRutinaId == null) ModoDelSelector.Agregar else ModoDelSelector.Cambiar(ejercicioRutinaId),
        )
    }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is EventoDelSelector.Cambiado -> {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    alCambiar(evento.ejercicioRutinaId, evento.nombreAnterior, evento.nombreNuevo)
                }
                is EventoDelSelector.ElegidoParaAgregar -> alElegirParaAgregar(evento.ejercicioId)
                // Sin esperar a que se cierre: un nuevo evento no tiene que quedar detrás de este aviso.
                EventoDelSelector.NoSePudoCambiar -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.entrenamiento_sesion_cambiar_error))
                }
                EventoDelSelector.SinConexion -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.entrenamiento_selector_snackbar_sin_conexion))
                }
            }
        }
    }

    SelectorDeEjercicioContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onTextoChange = viewModel::onTextoChange,
        onGrupoChange = viewModel::onGrupoChange,
        onLimpiarFiltros = viewModel::limpiarFiltros,
        onReintentar = viewModel::onReintentar,
        onEjercicioClick = viewModel::onEjercicioElegido,
    )
}

@Composable
fun SelectorDeEjercicioContent(
    state: SelectorDeEjercicioUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onTextoChange: (String) -> Unit,
    onGrupoChange: (String?) -> Unit,
    onLimpiarFiltros: () -> Unit,
    onReintentar: () -> Unit,
    onEjercicioClick: (Ejercicio) -> Unit,
) {
    val vista = state.vista
    val muestraFiltros = vista == VistaDelSelector.Lista || vista == VistaDelSelector.SinResultados
    val filtrosEnLista = LocalDensity.current.fontScale >= ESCALA_FILTROS_EN_LISTA
    val titulo = if (state.modo is ModoDelSelector.Cambiar) {
        stringResource(R.string.entrenamiento_selector_titulo_cambiar)
    } else {
        stringResource(R.string.entrenamiento_selector_titulo_agregar)
    }
    val cantidad = state.ejercicios?.size ?: 0
    // La cantidad se anuncia solo si el alumno tocó los filtros: al abrir (y mientras el chip del original se
    // resuelve contra el catálogo) la pantalla ya se lee sola y un conteo intermedio sería ruido.
    var filtroTocado by remember { mutableStateOf(false) }
    val alCambiarTexto = { texto: String -> filtroTocado = true; onTextoChange(texto) }
    val alCambiarGrupo = { grupoId: String? -> filtroTocado = true; onGrupoChange(grupoId) }
    val alLimpiarFiltros = { filtroTocado = true; onLimpiarFiltros() }
    val anuncio = if (filtroTocado && vista == VistaDelSelector.Lista) {
        pluralStringResource(R.plurals.entrenamiento_selector_resultados, cantidad, cantidad)
    } else {
        ""
    }

    GlassScreen(
        gradient = GlassGradient.Training,
        scrollable = false,
        topBar = {
            GlassTopBar(
                title = titulo,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.entrenamiento_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = { SnackbarHost(hostState = snackbarHostState) },
    ) {
        when (vista) {
            VistaDelSelector.SinConexion -> {
                MensajeConAccion(
                    titulo = stringResource(R.string.entrenamiento_selector_sin_conexion_titulo),
                    cuerpo = stringResource(R.string.entrenamiento_selector_sin_conexion_cuerpo),
                    accion = stringResource(R.string.entrenamiento_selector_reintentar),
                    revisando = state.sincronizando,
                    onAccion = onReintentar,
                    alFinal = {},
                    // Dentro del scroll del mensaje: con fuente grande no le quita lugar fijo a la acción.
                    alInicio = { Contexto(state.ejercicioACambiar) },
                )
            }
            VistaDelSelector.Error -> {
                MensajeConAccion(
                    titulo = stringResource(R.string.entrenamiento_selector_error_titulo),
                    cuerpo = stringResource(R.string.entrenamiento_selector_error_cuerpo),
                    accion = stringResource(R.string.entrenamiento_selector_reintentar),
                    revisando = state.sincronizando,
                    onAccion = onReintentar,
                    alFinal = {},
                    // Dentro del scroll del mensaje: con fuente grande no le quita lugar fijo a la acción.
                    alInicio = { Contexto(state.ejercicioACambiar) },
                )
            }
            else -> {
                if (!filtrosEnLista) {
                    Contexto(state.ejercicioACambiar)
                    if (muestraFiltros) {
                        Filtros(state, alCambiarTexto, alCambiarGrupo)
                        Spacer(Modifier.height(GlassSpacing.m))
                    }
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
                    if (filtrosEnLista) {
                        item(key = "filtros") {
                            Column {
                                Contexto(state.ejercicioACambiar)
                                if (muestraFiltros) Filtros(state, alCambiarTexto, alCambiarGrupo)
                            }
                        }
                    }
                    when (vista) {
                        VistaDelSelector.Cargando -> item(key = "cargando") {
                            CargandoConTexto(
                                texto = stringResource(R.string.entrenamiento_selector_cargando),
                                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        VistaDelSelector.CatalogoVacio -> item(key = "catalogo-vacio") {
                            Mensaje(
                                titulo = stringResource(R.string.entrenamiento_selector_vacio_titulo),
                                cuerpo = stringResource(R.string.entrenamiento_selector_vacio_cuerpo),
                            )
                        }
                        VistaDelSelector.SinResultados -> item(key = "sin-resultados") {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Mensaje(
                                    titulo = stringResource(R.string.entrenamiento_selector_sin_resultados_titulo),
                                    cuerpo = stringResource(R.string.entrenamiento_selector_sin_resultados_cuerpo),
                                )
                                if (state.hayFiltros) {
                                    GlassTextButton(
                                        text = stringResource(R.string.entrenamiento_selector_limpiar),
                                        onClick = alLimpiarFiltros,
                                    )
                                }
                            }
                        }
                        VistaDelSelector.Lista -> items(state.ejercicios.orEmpty(), key = { it.id }) { ejercicio ->
                            EjercicioDelSelector(
                                ejercicio = ejercicio,
                                yaEsta = ejercicio.id in state.idsEnLaSesion,
                                onClick = { onEjercicioClick(ejercicio) },
                            )
                        }
                        // Los dos mensajes con acción se dibujan fuera de la lista.
                        VistaDelSelector.SinConexion, VistaDelSelector.Error -> Unit
                    }
                    item(key = "pie") { Spacer(Modifier.height(GlassSpacing.xxl)) }
                }
            }
        }
    }
}

/** Qué se está cambiando (solo al cambiar) y que la rutina no cambia, siempre a la vista (spec 13.8). */
@Composable
private fun Contexto(ejercicioACambiar: String?) {
    val colors = GlasserTheme.colors
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = GlassSpacing.m)) {
        if (ejercicioACambiar != null) {
            Text(
                text = stringResource(R.string.entrenamiento_selector_cambiando, ejercicioACambiar),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
        }
        Text(
            text = stringResource(R.string.entrenamiento_selector_aviso_rutina),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

/** Buscador y chips de grupo muscular ("Todos" más los grupos del catálogo). */
@Composable
private fun Filtros(
    state: SelectorDeEjercicioUiState,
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
            label = stringResource(R.string.entrenamiento_selector_buscar),
            leadingIcon = R.drawable.ic_search,
            imeAction = ImeAction.Done,
            modifier = Modifier.weight(1f),
        )
        if (state.texto.isNotEmpty()) {
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.entrenamiento_selector_borrar_cd),
                onClick = { onTextoChange("") },
            )
        }
    }
    Spacer(Modifier.height(GlassSpacing.s))
    // Selección única: TalkBack dice "Pecho, seleccionado, 2 de 9" con la información de colección del grupo.
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { collectionInfo = CollectionInfo(rowCount = state.grupos.size + 1, columnCount = 1) },
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
    ) {
        GlassSelectionChip(
            text = stringResource(R.string.entrenamiento_selector_todos),
            selected = state.grupoSeleccionadoId == null,
            onClick = { onGrupoChange(null) },
            modifier = Modifier.semantics { collectionItemInfo = CollectionItemInfo(0, 1, 0, 1) },
        )
        state.grupos.forEachIndexed { posicion, grupo ->
            GlassSelectionChip(
                text = grupo.nombre,
                selected = state.grupoSeleccionadoId == grupo.id,
                onClick = { onGrupoChange(grupo.id) },
                modifier = Modifier.semantics { collectionItemInfo = CollectionItemInfo(posicion + 1, 1, 0, 1) },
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

/**
 * Un ejercicio del catálogo. Con [yaEsta] no se puede elegir y lo dice por texto, no solo por color: nombre y grupo
 * van en un `FlowRow` con el chip, que baja de línea con fuente grande.
 */
@Composable
private fun EjercicioDelSelector(ejercicio: Ejercicio, yaEsta: Boolean, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val grupo = ejercicio.grupoMuscular.nombre
    val descripcion = if (yaEsta) {
        stringResource(R.string.entrenamiento_selector_ya_esta_cd, ejercicio.nombre, grupo)
    } else {
        stringResource(R.string.entrenamiento_selector_item_cd, ejercicio.nombre, grupo)
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = descripcion
                if (yaEsta) disabled()
            },
        onClick = if (yaEsta) null else onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = ejercicio.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = grupo, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    if (yaEsta) GlassStatusChip(text = stringResource(R.string.entrenamiento_selector_ya_esta))
                }
            }
            if (!yaEsta) {
                GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
            }
        }
    }
}

private val PECHO = GrupoMuscular("g1", "Pecho")
private val ESPALDA = GrupoMuscular("g2", "Espalda")

private fun estadoDeEjemplo(modo: ModoDelSelector = ModoDelSelector.Cambiar("er-1")) = SelectorDeEjercicioUiState(
    modo = modo,
    ejercicioACambiar = if (modo is ModoDelSelector.Cambiar) "Press de banca plano con barra" else null,
    grupoSeleccionadoId = if (modo is ModoDelSelector.Cambiar) PECHO.id else null,
    grupos = listOf(PECHO, ESPALDA),
    ejercicios = listOf(
        Ejercicio("e1", "Aperturas con mancuernas", PECHO),
        Ejercicio("e2", "Press de banca plano con barra", PECHO),
    ),
    hayCopiaLocal = true,
    idsEnLaSesion = setOf("e2"),
)

@Composable
private fun SelectorDeEjemplo(state: SelectorDeEjercicioUiState) {
    GlasserTheme {
        SelectorDeEjercicioContent(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onTextoChange = {},
            onGrupoChange = {},
            onLimpiarFiltros = {},
            onReintentar = {},
            onEjercicioClick = {},
        )
    }
}

@Preview(name = "Selector del alumno — cambiar", widthDp = 360, heightDp = 640)
@Composable
private fun SelectorCambiarPreview() {
    SelectorDeEjemplo(estadoDeEjemplo())
}

@Preview(name = "Selector del alumno — agregar, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun SelectorAgregarFuenteGrandePreview() {
    SelectorDeEjemplo(estadoDeEjemplo(ModoDelSelector.Agregar))
}

@Preview(name = "Selector del alumno — sin conexión", widthDp = 360, heightDp = 640)
@Composable
private fun SelectorSinConexionPreview() {
    SelectorDeEjemplo(
        SelectorDeEjercicioUiState(
            modo = ModoDelSelector.Agregar,
            ejercicios = emptyList(),
            hayCopiaLocal = false,
            sincronizoAlgunaVez = true,
            errorSincro = ErrorDeCatalogo.SinConexion(),
        ),
    )
}
