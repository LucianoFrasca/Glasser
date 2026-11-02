package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPreviewSurface
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * La foto ampliada (docs/diseno/progreso.md 4.4 y 6.4): ajustada a la pantalla, sin zoom, con deslizar para pasar de foto o los
 * botones de abajo, y "Borrar foto" arriba con confirmación. Si no está en el celular se baja bajo demanda. Se cierra sola
 * cuando se borra la última foto.
 */
@Composable
fun FotoAmpliadaScreen(
    fotoId: String,
    onAtras: () -> Unit,
    viewModel: FotosViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val alVolver by rememberUpdatedState(onAtras)

    // La foto es un dato de salud: sin capturas de pantalla ni vista previa en recientes (D-149).
    PantallaProtegida()

    LaunchedEffect(state.fotos?.isEmpty()) { if (state.fotos?.isEmpty() == true) alVolver() }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            snackbarHostState.currentSnackbarData?.dismiss()
            launch {
                snackbarHostState.showSnackbar(
                    resources.getString(
                        when (evento) {
                            EventoDeFotos.FotoBorrada -> R.string.progreso_foto_borrada
                            EventoDeFotos.SinConexionParaBorrar -> R.string.progreso_borrar_sin_conexion
                            EventoDeFotos.NoSePudoBorrar -> R.string.progreso_borrar_error
                        },
                    ),
                )
            }
        }
    }

    FotoAmpliadaContent(
        fotos = state.fotos,
        fotoIdInicial = fotoId,
        descargas = state.descargas,
        borrando = state.borrando,
        snackbarHostState = snackbarHostState,
        onAtras = onAtras,
        onDescargar = viewModel::onDescargar,
        onBorrar = viewModel::onBorrar,
    )
}

@Composable
fun FotoAmpliadaContent(
    fotos: List<FotoDeProgreso>?,
    fotoIdInicial: String,
    descargas: Map<String, EstadoDeDescarga>,
    borrando: Boolean,
    snackbarHostState: SnackbarHostState,
    onAtras: () -> Unit,
    onDescargar: (fotoId: String) -> Unit,
    onBorrar: (fotoId: String) -> Unit,
) {
    var borrarDe by rememberSaveable { mutableStateOf<String?>(null) }
    val lista = fotos.orEmpty()
    val paginador = rememberPagerState(initialPage = lista.indexOfFirst { it.id == fotoIdInicial }.coerceAtLeast(0)) { lista.size }
    val actual = lista.getOrNull(paginador.currentPage)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = actual?.let { fechaLarga(it.fecha) }.orEmpty(),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.progreso_volver_cd),
                        onClick = onAtras,
                    )
                },
                action = {
                    // Lo destructivo va arriba, lejos del pulgar.
                    if (actual != null) {
                        GlassIconButton(
                            icon = R.drawable.ic_trash,
                            contentDescription = stringResource(R.string.progreso_ampliada_borrar),
                            onClick = { borrarDe = actual.id },
                            enabled = !borrando,
                        )
                    }
                },
            )
        },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState, modifier = Modifier.padding(horizontal = GlassSpacing.m))
                if (actual != null) PieDeLaAmpliada(actual, paginador, lista.size)
            }
        },
        scrollable = false,
    ) {
        if (lista.isEmpty()) return@GlassScreen
        HorizontalPager(
            state = paginador,
            key = { lista[it].id },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { pagina ->
            val foto = lista[pagina]
            ImagenAmpliada(
                foto = foto,
                descripcion = rememberResources().getString(R.string.progreso_ampliada_cd, fechaLarga(foto.fecha), pagina + 1, lista.size),
                descarga = descargas[foto.id],
                onDescargar = { onDescargar(foto.id) },
            )
        }
    }

    val porBorrar = borrarDe?.let { id -> lista.firstOrNull { it.id == id } }
    if (porBorrar != null) {
        DialogoBorrarFoto(
            foto = porBorrar,
            onCancelar = { borrarDe = null },
            onConfirmar = {
                borrarDe = null
                onBorrar(porBorrar.id)
            },
        )
    }
}

/** La foto en grande, o el estado de su descarga si todavía no está en el celular. */
@Composable
private fun ImagenAmpliada(foto: FotoDeProgreso, descripcion: String, descarga: EstadoDeDescarga?, onDescargar: () -> Unit) {
    val colors = GlasserTheme.colors
    var fallo by remember(foto.rutaLocal) { mutableStateOf(false) }
    // Una foto que está en el backend y no en el celular se baja al abrirla, una vez.
    LaunchedEffect(foto.id, foto.rutaLocal) { if (foto.rutaLocal == null && descarga == null) onDescargar() }

    Box(modifier = Modifier.fillMaxSize().semantics { contentDescription = descripcion }, contentAlignment = Alignment.Center) {
        when {
            foto.rutaLocal != null && !fallo -> AsyncImage(
                model = File(foto.rutaLocal),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = { fallo = true },
                modifier = Modifier.fillMaxSize(),
            )
            foto.rutaLocal == null && descarga != EstadoDeDescarga.ERROR && descarga != EstadoDeDescarga.SIN_CONEXION -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = stringResource(R.string.progreso_ampliada_descargando),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(GlassSpacing.l)) {
                GlassIcon(icon = R.drawable.ic_image, tint = colors.textSecondary, size = 32.dp)
                Spacer(Modifier.height(GlassSpacing.xs))
                Text(
                    text = stringResource(
                        if (descarga == EstadoDeDescarga.SIN_CONEXION) R.string.progreso_ampliada_sin_conexion else R.string.progreso_ampliada_error,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (foto.rutaLocal == null) {
                    GlassTextButton(
                        text = stringResource(R.string.progreso_reintentar),
                        onClick = onDescargar,
                        tone = GlassTextButtonTone.Accent,
                    )
                }
            }
        }
    }
}

/** El estado de subida de la foto y los botones para pasar de una a otra, en la mitad inferior. */
@Composable
private fun PieDeLaAmpliada(foto: FotoDeProgreso, paginador: PagerState, total: Int) {
    val colors = GlasserTheme.colors
    val alcance = rememberCoroutineScope()
    val (texto, icono) = when (foto.estado) {
        EstadoDeFoto.SUBIDA -> R.string.progreso_marca_subida to R.drawable.ic_check
        EstadoDeFoto.PENDIENTE_DE_SUBIDA -> R.string.progreso_ampliada_pendiente to R.drawable.ic_arrow_up
        EstadoDeFoto.ERROR -> R.string.progreso_marca_no_enviado to R.drawable.ic_alert
    }
    Column(modifier = Modifier.padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
            GlassIcon(icon = icono, tint = colors.textSecondary, size = 16.dp)
            Spacer(Modifier.width(GlassSpacing.xs))
            Text(text = stringResource(texto), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.height(GlassSpacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GlassIconButton(
                icon = R.drawable.ic_arrow_left,
                contentDescription = stringResource(R.string.progreso_ampliada_anterior),
                onClick = { alcance.launch { paginador.animateScrollToPage(paginador.currentPage - 1) } },
                enabled = paginador.currentPage > 0,
            )
            GlassIconButton(
                icon = R.drawable.ic_arrow_right,
                contentDescription = stringResource(R.string.progreso_ampliada_siguiente),
                onClick = { alcance.launch { paginador.animateScrollToPage(paginador.currentPage + 1) } },
                enabled = paginador.currentPage < total - 1,
            )
        }
    }
}

/** Confirmación de borrar una foto: "Cancelar" es el foco inicial y no hay borrado de un solo toque. */
@Composable
private fun DialogoBorrarFoto(foto: FotoDeProgreso, onCancelar: () -> Unit, onConfirmar: () -> Unit) {
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.progreso_borrar_foto_titulo),
        contenido = {
            Text(
                text = stringResource(R.string.progreso_borrar_foto_cuerpo, fechaLarga(foto.fecha)),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.progreso_borrar_cancelar),
                onClick = onCancelar,
                tone = GlassTextButtonTone.Accent,
                // En modo táctil el `clickable` del botón no toma foco: sin `focusable`, requestFocus no hace nada (como en la 10b).
                modifier = Modifier.focusRequester(foco).focusable(),
            )
            GlassDestructiveButton(text = stringResource(R.string.progreso_borrar_confirmar), onClick = onConfirmar, modifier = Modifier)
        },
    )
}

@Preview(name = "Foto ampliada", widthDp = 360, heightDp = 640)
@Composable
private fun FotoAmpliadaPreview() {
    GlassPreviewSurface {
        val hoy = LocalDate.of(2026, 10, 30)
        FotoAmpliadaContent(
            fotos = listOf(
                FotoDeProgreso("f0", hoy, Instant.EPOCH, null, EstadoDeFoto.PENDIENTE_DE_SUBIDA),
                FotoDeProgreso("f1", hoy.minusDays(1), Instant.EPOCH, null, EstadoDeFoto.SUBIDA),
            ),
            fotoIdInicial = "f0",
            descargas = mapOf("f0" to EstadoDeDescarga.ERROR),
            borrando = false,
            snackbarHostState = SnackbarHostState(),
            onAtras = {},
            onDescargar = {},
            onBorrar = {},
        )
    }
}
