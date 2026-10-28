package com.glasser.android.feature.entrenamiento.ui

import android.content.res.Resources
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.descansoCorto
import com.glasser.android.feature.rutinas.ui.descansoHablado
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberAvisoDeMovimiento
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Pantalla Sesión del alumno: los ejercicios del día con lo que se hizo y lo que falta, y "Registrar serie"
 * al pie. [onRegistrarSerie] abre Registrar serie del ejercicio indicado; [onCambiarEjercicio] y [onAgregarEjercicio]
 * abren el selector para reemplazar un ejercicio sin series o sumar un extra (spec 13); [onAbrirCronometro] vuelve al
 * cronómetro desde la tarjeta de descanso; [onVolver] sale sin finalizar; [onFinalizada] sale cuando la sesión
 * terminó y [onVolverAHoy] es la salida del estado de error.
 */
@Composable
fun SesionScreen(
    onVolver: () -> Unit,
    onVolverAHoy: () -> Unit,
    onRegistrarSerie: (ejercicioRutinaId: String) -> Unit,
    onCambiarEjercicio: (ejercicioRutinaId: String) -> Unit,
    onAgregarEjercicio: () -> Unit,
    onAbrirCronometro: () -> Unit,
    onFinalizada: () -> Unit,
    viewModel: SesionViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val alFinalizar by rememberUpdatedState(onFinalizada)
    val avisarAlLector = rememberAvisoDeMovimiento(LocalHapticFeedback.current)

    MantenerPantallaEncendida()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPantallaVisible() }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is EventoDeSesion.SerieDeshecha ->
                    avisarAlLector(resources.getString(R.string.entrenamiento_serie_deshecha, evento.numero))
                EventoDeSesion.NoSePuedeDeshacer -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.entrenamiento_deshacer_no_se_puede))
                }
                EventoDeSesion.NoSePudoFinalizar -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.entrenamiento_sesion_finalizar_error))
                }
                EventoDeSesion.Finalizada -> alFinalizar()
            }
        }
    }

    SesionContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onVolverAHoy = onVolverAHoy,
        onRegistrarSerie = onRegistrarSerie,
        onCambiarEjercicio = onCambiarEjercicio,
        onAgregarEjercicio = onAgregarEjercicio,
        onAbrirCronometro = onAbrirCronometro,
        onDeshacer = viewModel::onDeshacer,
        onCambioAtendido = viewModel::onCambioAtendido,
        onDeshacerDescartado = viewModel::onDeshacerDescartado,
        onFinalizar = viewModel::onFinalizar,
        onSeguirEntrenando = viewModel::onSeguirEntrenando,
        onConfirmarFinalizar = viewModel::onConfirmarFinalizar,
    )
}

@Composable
fun SesionContent(
    state: SesionUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onVolverAHoy: () -> Unit,
    onRegistrarSerie: (ejercicioRutinaId: String) -> Unit,
    onCambiarEjercicio: (ejercicioRutinaId: String) -> Unit,
    onAgregarEjercicio: () -> Unit,
    onAbrirCronometro: () -> Unit,
    onDeshacer: () -> Unit,
    onCambioAtendido: () -> Unit,
    onDeshacerDescartado: (serieId: String) -> Unit,
    onFinalizar: () -> Unit,
    onSeguirEntrenando: () -> Unit,
    onConfirmarFinalizar: () -> Unit,
) {
    val contenido = state as? SesionUiState.Contenido
    val titulo = if (contenido != null) {
        etiquetaDia(contenido.posicionDelDia, contenido.nombreDelDia)
    } else {
        stringResource(R.string.entrenamiento_sesion_titulo_generico)
    }

    AvisoDeSerieGuardada(
        deshacer = contenido?.deshacer,
        snackbarHostState = snackbarHostState,
        onDeshacer = onDeshacer,
        onDeshacerDescartado = onDeshacerDescartado,
    )

    GlassScreen(
        gradient = GlassGradient.Training,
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
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    AvisoConAccion(data = data, descripcionDeLaAccion = contenido?.deshacer?.descripcion())
                }
                if (contenido != null) PieDeAccionPrimaria { BotonDelPie(contenido, onRegistrarSerie, onFinalizar) }
            }
        },
        scrollable = false,
    ) {
        when (state) {
            SesionUiState.Cargando -> CargandoConTexto(texto = stringResource(R.string.entrenamiento_sesion_cargando))
            SesionUiState.NoDisponible -> ErrorAlAbrirEntrenamiento(onVolverAHoy)
            is SesionUiState.Contenido -> {
                // Fija sobre la lista: no se va con el scroll ni la mueve al cambiar de estado (spec 5.4).
                state.descanso?.let { TarjetaDeDescanso(it, onClick = onAbrirCronometro) }
                ListaDeEjercicios(
                    contenido = state,
                    modifier = Modifier.weight(1f),
                    onRegistrarSerie = onRegistrarSerie,
                    onCambiarEjercicio = onCambiarEjercicio,
                    onAgregarEjercicio = onAgregarEjercicio,
                    onDeshacer = onDeshacer,
                    onCambioAtendido = onCambioAtendido,
                    onFinalizar = onFinalizar,
                )
            }
        }
    }

    if (contenido?.confirmandoFinalizar == true) {
        DialogoFinalizar(
            hayAlgunaSerie = contenido.hayAlgunaSerie,
            seriesQueFaltan = contenido.seriesQueFaltan,
            onSeguirEntrenando = onSeguirEntrenando,
            onConfirmar = onConfirmarFinalizar,
        )
    }
}

/**
 * El `Snackbar` "Serie guardada" con "Deshacer" (spec 5.7): dura la ventana de [SnackbarDuration.Long] (10 s,
 * que el sistema alarga con TalkBack) y cada serie guardada reemplaza al anterior. Si se cierra solo o la
 * pantalla se va, esa serie ya no se ofrece. La acción llama a [onDeshacer]; si ya no se puede, el
 * ViewModel avisa. Solo se ofrece cuando se llega desde Registrar serie sin cronómetro: con cronómetro
 * lo ofrece el propio Cronómetro durante la ventana real y Sesión no lo vuelve a ofrecer (D-86).
 */
@Composable
private fun AvisoDeSerieGuardada(
    deshacer: DeshacerDisponible?,
    snackbarHostState: SnackbarHostState,
    onDeshacer: () -> Unit,
    onDeshacerDescartado: (serieId: String) -> Unit,
) {
    val mensaje = stringResource(R.string.entrenamiento_serie_guardada)
    val accion = stringResource(R.string.entrenamiento_deshacer)
    val alDeshacer by rememberUpdatedState(onDeshacer)
    val alDescartar by rememberUpdatedState(onDeshacerDescartado)
    val serieActual by rememberUpdatedState(deshacer?.serieId)

    LaunchedEffect(deshacer?.serieId) {
        val serieId = deshacer?.serieId ?: return@LaunchedEffect
        val resultado = snackbarHostState.showSnackbar(
            message = mensaje,
            actionLabel = accion,
            duration = SnackbarDuration.Long,
        )
        when (resultado) {
            SnackbarResult.ActionPerformed -> alDeshacer()
            SnackbarResult.Dismissed -> alDescartar(serieId)
        }
    }
    // Al salir de la pantalla (abrir Registrar serie, atrás) el aviso se va y la serie ya no se ofrece.
    DisposableEffect(Unit) {
        onDispose { serieActual?.let { alDescartar(it) } }
    }
}

/** Un `Snackbar` de M3 cuya acción (≥ 48 dp) puede tener un nombre accesible más completo que su texto. */
@Composable
private fun AvisoConAccion(data: SnackbarData, descripcionDeLaAccion: String?) {
    AvisoDeSerie(
        mensaje = data.visuals.message,
        accion = data.visuals.actionLabel,
        descripcionDeLaAccion = descripcionDeLaAccion,
        onAccion = { data.performAction() },
    )
}

/**
 * El aviso de una serie (Sesión y Cronómetro): [mensaje] y, si hay [accion], un botón de ≥ 48 dp cuyo nombre
 * accesible puede ser más completo que su texto ([descripcionDeLaAccion]).
 */
@Composable
internal fun AvisoDeSerie(
    mensaje: String,
    accion: String?,
    descripcionDeLaAccion: String?,
    onAccion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        modifier = modifier.padding(GlassSpacing.m),
        action = accion?.let { texto ->
            @Composable {
                TextButton(
                    onClick = onAccion,
                    modifier = Modifier.semantics { descripcionDeLaAccion?.let { contentDescription = it } },
                    colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
                ) { Text(text = texto) }
            }
        },
    ) { Text(text = mensaje) }
}

@Composable
private fun DeshacerDisponible.descripcion(): String =
    stringResource(R.string.entrenamiento_deshacer_cd, numero, ejercicioNombre)

/** "Registrar serie {k}" o, con todo hecho, "Finalizar entrenamiento": 56 dp, a ancho completo, en el pie. */
@Composable
private fun BotonDelPie(
    contenido: SesionUiState.Contenido,
    onRegistrarSerie: (ejercicioRutinaId: String) -> Unit,
    onFinalizar: () -> Unit,
) {
    val proxima = contenido.proxima
    if (proxima != null) {
        val descripcion = stringResource(R.string.entrenamiento_sesion_registrar_serie_cd, proxima.numero, proxima.ejercicioNombre)
        GlassPrimaryButton(
            text = stringResource(R.string.entrenamiento_sesion_registrar_serie, proxima.numero),
            onClick = { onRegistrarSerie(proxima.ejercicioRutinaId) },
            enabled = !contenido.finalizando,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = descripcion },
        )
    } else {
        GlassPrimaryButton(
            text = stringResource(R.string.entrenamiento_sesion_finalizar),
            onClick = onFinalizar,
            enabled = !contenido.finalizando,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Lo que dice la tarjeta de [ejercicioRutinaId] como región viva al volver de cambiarlo. */
private data class AnuncioDelCambio(val ejercicioRutinaId: String, val texto: String)

@Composable
private fun ListaDeEjercicios(
    contenido: SesionUiState.Contenido,
    onRegistrarSerie: (ejercicioRutinaId: String) -> Unit,
    onCambiarEjercicio: (ejercicioRutinaId: String) -> Unit,
    onAgregarEjercicio: () -> Unit,
    onDeshacer: () -> Unit,
    onCambioAtendido: () -> Unit,
    onFinalizar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val avisosAntes = if (contenido.sinConexion) 1 else 0
    val indiceDelActual = contenido.ejercicios.indexOfFirst { it.estado == EstadoDeEjercicio.ACTUAL }
    // Al abrir por primera vez, la lista queda en el ejercicio actual: con muchos ejercicios no hay que
    // buscarlo. Al volver de Registrar serie no se mueve (rememberLazyListState conserva el scroll).
    var yaAbierta by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (yaAbierta) return@LaunchedEffect
        yaAbierta = true
        if (indiceDelActual > 0) listState.scrollToItem(avisosAntes + indiceDelActual)
    }

    // Posición de una tarjeta en la lista: primero los del día y después los extras.
    fun posicionDeLaTarjeta(ejercicioId: String): Int {
        val delDia = contenido.ejercicios.indexOfFirst { it.ejercicioRutinaId == ejercicioId }
        if (delDia >= 0) return delDia
        val extra = contenido.extras.indexOfFirst { it.ejercicioRutinaId == ejercicioId }
        return if (extra >= 0) contenido.ejercicios.size + extra else -1
    }

    // Al volver con una serie para deshacer (spec 5.9), la lista va a la tarjeta de ese ejercicio y el foco de
    // accesibilidad queda en ella; el Snackbar no lo toma. Cada serie se atiende una sola vez, también si la
    // pantalla se recrea.
    val deshacer = contenido.deshacer
    var serieAtendida by rememberSaveable { mutableStateOf<String?>(null) }
    var ejercicioAEnfocar by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(deshacer?.serieId) {
        if (deshacer == null || deshacer.serieId == serieAtendida) return@LaunchedEffect
        serieAtendida = deshacer.serieId
        val posicion = posicionDeLaTarjeta(deshacer.ejercicioRutinaId)
        if (posicion < 0) return@LaunchedEffect
        listState.scrollToItem(avisosAntes + posicion)
        ejercicioAEnfocar = deshacer.ejercicioRutinaId
    }

    // Al volver del selector con un ejercicio cambiado (spec 13.10): la lista va a esa tarjeta y el foco queda en
    // ella. "Cambiaste X por Y." lo dice la propia tarjeta como región viva, una sola vez: el texto vive en esta
    // pantalla y no se repite al recrearla.
    val cambiado = contenido.cambiado
    val resources = rememberResources()
    var anuncioDelCambio by remember { mutableStateOf<AnuncioDelCambio?>(null) }
    val alAtenderElCambio by rememberUpdatedState(onCambioAtendido)
    LaunchedEffect(cambiado) {
        if (cambiado == null) return@LaunchedEffect
        val posicion = posicionDeLaTarjeta(cambiado.ejercicioRutinaId)
        if (posicion >= 0) {
            anuncioDelCambio = AnuncioDelCambio(
                cambiado.ejercicioRutinaId,
                resources.getString(
                    R.string.entrenamiento_sesion_cambiado_anuncio,
                    cambiado.nombreAnterior,
                    cambiado.nombreNuevo,
                ),
            )
            listState.scrollToItem(avisosAntes + posicion)
            ejercicioAEnfocar = cambiado.ejercicioRutinaId
        }
        alAtenderElCambio()
    }

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(top = GlassSpacing.s, bottom = GlassSpacing.l),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
    ) {
        if (contenido.sinConexion) {
            item(key = "sin-conexion") {
                Text(
                    text = stringResource(R.string.entrenamiento_sync_sin_conexion),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlasserTheme.colors.textSecondary,
                )
            }
        }
        items(contenido.ejercicios, key = { it.ejercicioRutinaId }) { ejercicio ->
            TarjetaDeEjercicio(
                ejercicio = ejercicio,
                deshacer = deshacer?.takeIf { it.ejercicioRutinaId == ejercicio.ejercicioRutinaId },
                enfocar = ejercicioAEnfocar == ejercicio.ejercicioRutinaId,
                onEnfocada = { ejercicioAEnfocar = null },
                puedeCambiar = ejercicio.puedeCambiar,
                puedeEditar = !contenido.finalizando,
                anuncio = anuncioDelCambio?.takeIf { it.ejercicioRutinaId == ejercicio.ejercicioRutinaId }?.texto,
                onClick = { onRegistrarSerie(ejercicio.ejercicioRutinaId) },
                onCambiar = { onCambiarEjercicio(ejercicio.ejercicioRutinaId) },
                onDeshacer = onDeshacer,
            )
        }
        items(contenido.extras, key = { it.ejercicioRutinaId }) { extra ->
            TarjetaDeExtra(
                extra = extra,
                deshacer = deshacer?.takeIf { it.ejercicioRutinaId == extra.ejercicioRutinaId },
                enfocar = ejercicioAEnfocar == extra.ejercicioRutinaId,
                onEnfocada = { ejercicioAEnfocar = null },
                puedeSumarSerie = !contenido.finalizando,
                onClick = { onRegistrarSerie(extra.ejercicioRutinaId) },
                onDeshacer = onDeshacer,
            )
        }
        // Siempre visible, lejos del pulgar como "Finalizar entrenamiento": es una acción poco frecuente (13.3).
        item(key = "agregar") {
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_sesion_agregar),
                onClick = onAgregarEjercicio,
                modifier = Modifier.fillMaxWidth(),
                enabled = !contenido.finalizando,
                tone = GlassTextButtonTone.Accent,
                icon = R.drawable.ic_plus,
            )
        }
        // Con todo hecho el botón del pie ya es "Finalizar": queda una sola vía.
        if (contenido.proxima != null) {
            item(key = "finalizar") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GlassTextButton(
                        text = stringResource(R.string.entrenamiento_sesion_finalizar),
                        onClick = onFinalizar,
                        enabled = !contenido.finalizando,
                    )
                }
            }
        }
    }
}

/**
 * Tarjeta chica "Descanso mm:ss" (spec 5.4 y 7.7), fija sobre la lista mientras exista el descanso: un toque
 * vuelve al Cronómetro. Al llegar a 00:00 no desaparece: pasa a "Listo, seguí con la serie k" y se queda hasta
 * que se registre esa serie o se omita el descanso. TalkBack no lee cada segundo: la tarjeta se lee al enfocarla,
 * sin región viva, con el tiempo en decenas de segundos y el valor exacto en una acción.
 */
@Composable
private fun TarjetaDeDescanso(descanso: DescansoEnSesion, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val descripcion = if (descanso.terminado) {
        if (descanso.siguienteSinTotal) {
            stringResource(R.string.entrenamiento_sesion_descanso_terminado_extra_cd)
        } else {
            stringResource(R.string.entrenamiento_sesion_descanso_terminado_cd, descanso.siguienteNumero)
        }
    } else {
        resources.descripcionDelRestante(
            segundos = descanso.restanteSegundos,
            aproximada = R.string.entrenamiento_sesion_descanso_cd,
            poco = R.string.entrenamiento_sesion_descanso_poco_cd,
            exacta = R.string.entrenamiento_sesion_descanso_cd,
        )
    }
    val accionDeTiempoExacto = rememberAccionDeTiempoExacto(descanso.restanteSegundos)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = GlassSpacing.s)
            .semantics {
                contentDescription = descripcion
                if (!descanso.terminado) customActions = listOf(accionDeTiempoExacto)
            },
        variant = GlassCardVariant.Small,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (descanso.terminado) {
                    if (descanso.siguienteSinTotal) {
                        stringResource(R.string.entrenamiento_cronometro_listo_extra)
                    } else {
                        stringResource(R.string.entrenamiento_cronometro_estado_terminado, descanso.siguienteNumero)
                    }
                } else {
                    stringResource(R.string.entrenamiento_sesion_descanso_titulo)
                },
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatearCronometro(descanso.restanteSegundos),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(GlassSpacing.s))
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 20.dp)
        }
    }
}

/**
 * Un ejercicio del día. La tarjeta entera abre Registrar serie de ese ejercicio. Cualquiera se puede tocar,
 * sin respetar el orden. Un solo foco para TalkBack; la acción "Deshacer" de la última serie guardada
 * también se ofrece acá, para no tener que recorrer toda la lista hasta el `Snackbar`. Con [enfocar] la tarjeta
 * toma el foco una vez y avisa con [onEnfocada], para que al volver a pasar por ella con el scroll no lo robe.
 * Con [puedeCambiar] (sin series) al pie lleva "Cambiar ejercicio", un botón con su propio foco: la tarjeta no lo
 * fusiona con su descripción (spec 13.3 y 13.10). Mientras no [puedeEditar] (se está finalizando) el botón sigue en
 * su lugar pero deshabilitado, para que la lista no salte. Con [anuncio] la tarjeta lo dice como región viva
 * ("Cambiaste X por Y.").
 */
@Composable
private fun TarjetaDeEjercicio(
    ejercicio: EjercicioDeSesion,
    deshacer: DeshacerDisponible?,
    enfocar: Boolean,
    onEnfocada: () -> Unit,
    puedeCambiar: Boolean,
    puedeEditar: Boolean,
    anuncio: String?,
    onClick: () -> Unit,
    onCambiar: () -> Unit,
    onDeshacer: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val foco = remember { FocusRequester() }
    val alEnfocar by rememberUpdatedState(onEnfocada)
    LaunchedEffect(enfocar) {
        if (enfocar) {
            foco.requestFocus()
            alEnfocar()
        }
    }
    val descripcion = resources.descripcionDeEjercicio(ejercicio)
    val etiquetaDeshacer = deshacer?.let { stringResource(R.string.entrenamiento_deshacer_cd, it.numero, it.ejercicioNombre) }
    val completo = ejercicio.estado == EstadoDeEjercicio.COMPLETO

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco)
            // En modo táctil el `clickable` de la tarjeta no toma foco: sin esto, requestFocus no hace nada.
            .focusable()
            .semantics {
                contentDescription = descripcion
                if (anuncio != null) {
                    liveRegion = LiveRegionMode.Polite
                    stateDescription = anuncio
                }
                if (etiquetaDeshacer != null) {
                    customActions = listOf(CustomAccessibilityAction(etiquetaDeshacer) { onDeshacer(); true })
                }
            },
        variant = when (ejercicio.estado) {
            EstadoDeEjercicio.ACTUAL -> GlassCardVariant.Active
            EstadoDeEjercicio.COMPLETO -> GlassCardVariant.Completed
            EstadoDeEjercicio.PENDIENTE -> GlassCardVariant.Pending
        },
        onClick = onClick,
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_sesion_ejercicio_titulo, ejercicio.numero, ejercicio.nombre),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ChipDeEstado(ejercicio.estado)
            Text(
                text = pluralStringResource(
                    R.plurals.entrenamiento_sesion_progreso,
                    ejercicio.seriesPlanificadas,
                    ejercicio.seriesHechas,
                    ejercicio.seriesPlanificadas,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
        if (completo) ejercicio.reemplazaA?.let { LineaDeReemplazo(it) }
        if (!completo) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = resources.parametrosDeSesion(ejercicio),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            ejercicio.reemplazaA?.let { LineaDeReemplazo(it) }
            Text(
                text = ejercicio.ultimaVez?.let {
                    stringResource(R.string.entrenamiento_ultima_vez, formatearPeso(it.pesoCentesimasKg), it.repeticiones)
                } ?: stringResource(R.string.entrenamiento_ultima_vez_ninguna),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            ejercicio.cargaSugeridaKg?.let { kg ->
                Text(
                    text = stringResource(R.string.entrenamiento_carga_sugerida, formatearPeso((kg * 100).roundToInt())),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            ejercicio.nota?.let { nota ->
                Text(
                    text = stringResource(R.string.entrenamiento_nota, nota),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        if (ejercicio.series.isNotEmpty()) {
            Spacer(Modifier.height(GlassSpacing.s))
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
                ejercicio.series.forEach { serie -> FilaDeSerie(serie) }
            }
        }
        // La fila de acciones del pie (spec 5.3): sin series el ejercicio se puede cambiar; con una, ya no.
        if (puedeCambiar) {
            val descripcionDelCambio = stringResource(R.string.entrenamiento_sesion_cambiar_cd, ejercicio.nombre)
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_sesion_cambiar),
                onClick = onCambiar,
                modifier = Modifier.semantics { contentDescription = descripcionDelCambio },
                enabled = puedeEditar,
                tone = GlassTextButtonTone.Accent,
            )
        }
    }
}

/**
 * Un ejercicio extra de la sesión (spec 13.3). No tiene estado ni progreso "x de y" porque no tiene objetivo: se
 * distingue por el chip de texto "Extra" y el conteo de series. La tarjeta y "Registrar otra serie" abren Registrar
 * serie del extra; el botón tiene su propio foco para TalkBack.
 */
@Composable
private fun TarjetaDeExtra(
    extra: ExtraDeSesion,
    deshacer: DeshacerDisponible?,
    enfocar: Boolean,
    onEnfocada: () -> Unit,
    puedeSumarSerie: Boolean,
    onClick: () -> Unit,
    onDeshacer: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val foco = remember { FocusRequester() }
    val alEnfocar by rememberUpdatedState(onEnfocada)
    LaunchedEffect(enfocar) {
        if (enfocar) {
            foco.requestFocus()
            alEnfocar()
        }
    }
    val descripcion = resources.descripcionDeExtra(extra)
    val estado = stringResource(R.string.entrenamiento_chip_extra)
    val etiquetaDeshacer = deshacer?.let { stringResource(R.string.entrenamiento_deshacer_cd, it.numero, it.ejercicioNombre) }
    val descripcionOtraSerie = stringResource(R.string.entrenamiento_sesion_otra_serie_cd, extra.nombre)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco)
            .focusable()
            .semantics {
                contentDescription = descripcion
                stateDescription = estado
                if (etiquetaDeshacer != null) {
                    customActions = listOf(CustomAccessibilityAction(etiquetaDeshacer) { onDeshacer(); true })
                }
            },
        onClick = onClick,
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_sesion_ejercicio_titulo, extra.numero, extra.nombre),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            GlassStatusChip(text = estado, tone = GlassStatusTone.Neutral)
            Text(
                text = pluralStringResource(
                    R.plurals.entrenamiento_sesion_extra_series,
                    extra.seriesHechas,
                    extra.seriesHechas,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(
                R.string.entrenamiento_sesion_extra_descanso,
                resources.descansoCorto(extra.descansoSegundos),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.entrenamiento_sesion_extra_aviso),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Text(
            text = extra.ultimaVez?.let {
                stringResource(R.string.entrenamiento_ultima_vez, formatearPeso(it.pesoCentesimasKg), it.repeticiones)
            } ?: stringResource(R.string.entrenamiento_ultima_vez_ninguna),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
            extra.series.forEach { serie -> FilaDeSerie(serie) }
        }
        GlassTextButton(
            text = stringResource(R.string.entrenamiento_sesion_otra_serie),
            onClick = onClick,
            modifier = Modifier.semantics { contentDescription = descripcionOtraSerie },
            enabled = puedeSumarSerie,
            tone = GlassTextButtonTone.Accent,
        )
    }
}

/** "Reemplaza a Press de banca plano con barra solo en este entrenamiento." (spec 13.3). */
@Composable
private fun LineaDeReemplazo(original: String) {
    Text(
        text = stringResource(R.string.entrenamiento_sesion_reemplaza_a, original),
        style = MaterialTheme.typography.bodySmall,
        color = GlasserTheme.colors.textSecondary,
    )
}

@Composable
private fun ChipDeEstado(estado: EstadoDeEjercicio) {
    when (estado) {
        EstadoDeEjercicio.ACTUAL -> GlassStatusChip(
            text = stringResource(R.string.entrenamiento_chip_en_curso),
            tone = GlassStatusTone.Info,
        )
        EstadoDeEjercicio.COMPLETO -> GlassStatusChip(
            text = stringResource(R.string.entrenamiento_chip_completo),
            tone = GlassStatusTone.Positive,
            icon = R.drawable.ic_check,
        )
        EstadoDeEjercicio.PENDIENTE -> GlassStatusChip(
            text = stringResource(R.string.entrenamiento_chip_pendiente),
            tone = GlassStatusTone.Neutral,
        )
    }
}

/** "Serie 2 · 60 kg × 9 · RIR 2 · Sin enviar". Con "No se pudo enviar" lleva además el ícono de aviso. */
@Composable
private fun FilaDeSerie(serie: SerieDeSesion) {
    val texto = stringResource(R.string.entrenamiento_serie_fila, serie.numero, formatearPeso(serie.pesoCentesimasKg), serie.repeticiones)
        .let { base -> serie.rir?.let { stringResource(R.string.entrenamiento_serie_fila_rir, base, it) } ?: base }
        .let { base ->
            when (serie.marca) {
                MarcaDeEnvio.NINGUNA -> base
                MarcaDeEnvio.SIN_ENVIAR ->
                    stringResource(R.string.entrenamiento_serie_fila_marca, base, stringResource(R.string.entrenamiento_serie_sin_enviar))
                MarcaDeEnvio.NO_SE_PUDO_ENVIAR ->
                    stringResource(R.string.entrenamiento_serie_fila_marca, base, stringResource(R.string.entrenamiento_serie_no_se_pudo_enviar))
            }
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (serie.marca == MarcaDeEnvio.NO_SE_PUDO_ENVIAR) {
            // Decorativo: el texto ya dice "No se pudo enviar".
            GlassIcon(icon = R.drawable.ic_alert, tint = MaterialTheme.colorScheme.onSurface, size = 16.dp)
            Spacer(Modifier.width(GlassSpacing.xs))
        }
        Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = GlasserTheme.colors.textPrimary)
    }
}

/** Falta la copia del día o la sesión no existe: la única salida es volver a Hoy. */
@Composable
internal fun ErrorAlAbrirEntrenamiento(onVolverAHoy: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = GlassSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.l),
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_sesion_error_titulo),
            style = MaterialTheme.typography.titleMedium,
            color = GlasserTheme.colors.textPrimary,
        )
        GlassTextButton(
            text = stringResource(R.string.entrenamiento_sesion_volver_hoy),
            onClick = onVolverAHoy,
            tone = GlassTextButtonTone.Accent,
        )
    }
}

/**
 * "¿Finalizar el entrenamiento?" (spec 5.8). Con series sin hacer dice cuántas faltan; sin ninguna serie
 * registrada, el cuerpo cambia. "Seguir entrenando" es la salida segura y recibe el foco inicial.
 */
@Composable
private fun DialogoFinalizar(
    hayAlgunaSerie: Boolean,
    seriesQueFaltan: Int,
    onSeguirEntrenando: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    val cuerpo = if (hayAlgunaSerie) {
        pluralStringResource(R.plurals.entrenamiento_finalizar_cuerpo_faltan, seriesQueFaltan, seriesQueFaltan)
    } else {
        stringResource(R.string.entrenamiento_finalizar_cuerpo_ninguna)
    }
    GlassDialog(
        onDismiss = onSeguirEntrenando,
        titulo = stringResource(R.string.entrenamiento_finalizar_titulo),
        contenido = {
            Text(text = cuerpo, style = MaterialTheme.typography.bodyMedium, color = GlasserTheme.colors.textSecondary)
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_finalizar_seguir),
                onClick = onSeguirEntrenando,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_finalizar_confirmar),
                onClick = onConfirmar,
            )
        },
    )
}

/** "8-12 repeticiones · descanso 1 min 30 s". */
private fun Resources.parametrosDeSesion(ejercicio: EjercicioDeSesion): String {
    val descanso = if (ejercicio.descansoSegundos <= 0) {
        getString(R.string.entrenamiento_sin_descanso)
    } else {
        getString(R.string.entrenamiento_descanso_frase, descansoCorto(ejercicio.descansoSegundos))
    }
    return getQuantityString(
        R.plurals.entrenamiento_sesion_parametros,
        ejercicio.repeticionesMax,
        repeticionesCorto(ejercicio.repeticionesMin, ejercicio.repeticionesMax),
        descanso,
    )
}

/** "60 kilos" o "1 kilo", con coma decimal, para TalkBack. */
internal fun Resources.kilosHablados(centesimasKg: Int): String =
    getQuantityString(R.plurals.entrenamiento_kilos_hablado, if (centesimasKg == 100) 1 else 2, formatearPeso(centesimasKg))

/**
 * Lo que lee TalkBack de una tarjeta (spec 5.9): nombre y número, progreso, parámetros, última vez, carga
 * sugerida, nota y cada serie con su marca. El estado ("En curso", "Completada", "Pendiente") lo aporta la
 * tarjeta con su `stateDescription`, y el rol de botón, el sistema.
 */
private fun Resources.descripcionDeEjercicio(ejercicio: EjercicioDeSesion): String = buildList {
    add(getString(R.string.entrenamiento_sesion_tarjeta_cd_cabecera, ejercicio.nombre, ejercicio.numero))
    ejercicio.reemplazaA?.let { add(getString(R.string.entrenamiento_sesion_reemplaza_a, it).trimEnd('.')) }
    add(
        getQuantityString(
            R.plurals.entrenamiento_sesion_progreso,
            ejercicio.seriesPlanificadas,
            ejercicio.seriesHechas,
            ejercicio.seriesPlanificadas,
        ),
    )
    if (ejercicio.estado != EstadoDeEjercicio.COMPLETO) {
        val repeticiones = if (ejercicio.repeticionesMin == ejercicio.repeticionesMax) {
            getQuantityString(
                R.plurals.rutinas_repeticiones_hablado,
                ejercicio.repeticionesMin,
                ejercicio.repeticionesMin,
            )
        } else {
            getString(R.string.entrenamiento_reps_hablado_rango, ejercicio.repeticionesMin, ejercicio.repeticionesMax)
        }
        val descanso = if (ejercicio.descansoSegundos <= 0) {
            getString(R.string.entrenamiento_sin_descanso)
        } else {
            getString(R.string.entrenamiento_descanso_frase, descansoHablado(ejercicio.descansoSegundos))
        }
        add(getString(R.string.entrenamiento_sesion_tarjeta_cd_parametros, repeticiones, descanso))
        add(
            ejercicio.ultimaVez?.let {
                getString(R.string.entrenamiento_ultima_vez_hablada, kilosHablados(it.pesoCentesimasKg), it.repeticiones)
            } ?: getString(R.string.entrenamiento_ultima_vez_ninguna),
        )
        ejercicio.cargaSugeridaKg?.let {
            add(getString(R.string.entrenamiento_carga_sugerida_hablada, kilosHablados((it * 100).roundToInt())))
        }
        ejercicio.nota?.let { add(getString(R.string.entrenamiento_nota_hablada, it)) }
    }
    ejercicio.series.forEach { serie -> add(descripcionDeSerie(serie)) }
}.joinToString(separator = ". ", postfix = ".")

/**
 * Lo que lee TalkBack de la tarjeta de un extra (spec 13.10): nombre y número, conteo de series, descanso, el aviso
 * de que no cambia la rutina, última vez y cada serie. "Extra" lo aporta la tarjeta como su estado.
 */
private fun Resources.descripcionDeExtra(extra: ExtraDeSesion): String = buildList {
    add(getString(R.string.entrenamiento_sesion_tarjeta_cd_cabecera, extra.nombre, extra.numero))
    add(getQuantityString(R.plurals.entrenamiento_sesion_extra_series, extra.seriesHechas, extra.seriesHechas))
    add(getString(R.string.entrenamiento_sesion_extra_descanso, descansoHablado(extra.descansoSegundos)))
    add(getString(R.string.entrenamiento_sesion_extra_aviso).trimEnd('.'))
    add(
        extra.ultimaVez?.let {
            getString(R.string.entrenamiento_ultima_vez_hablada, kilosHablados(it.pesoCentesimasKg), it.repeticiones)
        } ?: getString(R.string.entrenamiento_ultima_vez_ninguna),
    )
    extra.series.forEach { serie -> add(descripcionDeSerie(serie)) }
}.joinToString(separator = ". ", postfix = ".")

/** "Serie 2, 60 kilos por 9, RIR 2, sin enviar", para TalkBack. */
private fun Resources.descripcionDeSerie(serie: SerieDeSesion): String {
    val base = getString(
        R.string.entrenamiento_serie_hablada,
        serie.numero,
        kilosHablados(serie.pesoCentesimasKg),
        serie.repeticiones,
    )
    val conRir = serie.rir?.let { getString(R.string.entrenamiento_serie_hablada_rir, base, it) } ?: base
    return when (serie.marca) {
        MarcaDeEnvio.NINGUNA -> conRir
        MarcaDeEnvio.SIN_ENVIAR ->
            getString(R.string.entrenamiento_serie_hablada_marca, conRir, getString(R.string.entrenamiento_serie_hablada_sin_enviar))
        MarcaDeEnvio.NO_SE_PUDO_ENVIAR ->
            getString(
                R.string.entrenamiento_serie_hablada_marca,
                conRir,
                getString(R.string.entrenamiento_serie_hablada_no_se_pudo_enviar),
            )
    }
}

private fun ejercicioDeEjemplo(
    numero: Int,
    nombre: String,
    estado: EstadoDeEjercicio,
    series: List<SerieDeSesion> = emptyList(),
    planificadas: Int = 4,
    ultimaVez: UltimaVezDeEjercicio? = UltimaVezDeEjercicio(6000, 10),
    cargaSugeridaKg: Double? = null,
    nota: String? = null,
) = EjercicioDeSesion(
    ejercicioRutinaId = "er-$numero",
    numero = numero,
    nombre = nombre,
    estado = estado,
    seriesPlanificadas = planificadas,
    repeticionesMin = 8,
    repeticionesMax = 12,
    descansoSegundos = 90,
    ultimaVez = ultimaVez,
    cargaSugeridaKg = cargaSugeridaKg,
    nota = nota,
    series = series,
)

private fun contenidoDeEjemplo() = SesionUiState.Contenido(
    posicionDelDia = 1,
    nombreDelDia = "Pecho y tríceps",
    ejercicios = listOf(
        ejercicioDeEjemplo(
            numero = 1,
            nombre = "Press de banca plano con barra",
            estado = EstadoDeEjercicio.ACTUAL,
            series = listOf(
                SerieDeSesion(1, 6000, 10, 2, MarcaDeEnvio.NINGUNA),
                SerieDeSesion(2, 6000, 9, null, MarcaDeEnvio.SIN_ENVIAR),
            ),
            cargaSugeridaKg = 60.0,
            nota = "Pausa de un segundo abajo",
        ),
        ejercicioDeEjemplo(2, "Aperturas con mancuernas", EstadoDeEjercicio.PENDIENTE, planificadas = 3),
        ejercicioDeEjemplo(
            numero = 3,
            nombre = "Fondos en banco",
            estado = EstadoDeEjercicio.COMPLETO,
            planificadas = 1,
            series = listOf(SerieDeSesion(1, 0, 12, null, MarcaDeEnvio.NO_SE_PUDO_ENVIAR)),
        ),
        ejercicioDeEjemplo(4, "Press inclinado con mancuernas", EstadoDeEjercicio.PENDIENTE, planificadas = 4)
            .copy(reemplazaA = "Cruces en polea"),
    ),
    extras = listOf(
        ExtraDeSesion(
            ejercicioRutinaId = "x-1",
            numero = 5,
            nombre = "Face pull",
            descansoSegundos = 90,
            ultimaVez = UltimaVezDeEjercicio(1500, 12),
            series = listOf(SerieDeSesion(1, 1500, 12, null, MarcaDeEnvio.NINGUNA)),
        ),
    ),
    sinConexion = true,
    proxima = ProximaSerie("er-1", "Press de banca plano con barra", 3),
    seriesQueFaltan = 5,
    hayAlgunaSerie = true,
    deshacer = null,
    confirmandoFinalizar = false,
    finalizando = false,
)

@Composable
private fun SesionDeEjemplo(state: SesionUiState) {
    GlasserTheme {
        SesionContent(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onVolverAHoy = {},
            onRegistrarSerie = {},
            onCambiarEjercicio = {},
            onAgregarEjercicio = {},
            onAbrirCronometro = {},
            onDeshacer = {},
            onCambioAtendido = {},
            onDeshacerDescartado = {},
            onFinalizar = {},
            onSeguirEntrenando = {},
            onConfirmarFinalizar = {},
        )
    }
}

@Preview(name = "Sesión — contenido", widthDp = 360, heightDp = 720)
@Composable
private fun SesionContenidoPreview() {
    SesionDeEjemplo(contenidoDeEjemplo())
}

@Preview(name = "Sesión — fuente 200 % a 320 dp", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun SesionFuenteGrandePreview() {
    SesionDeEjemplo(contenidoDeEjemplo())
}

@Preview(name = "Sesión — no disponible", widthDp = 360, heightDp = 480)
@Composable
private fun SesionNoDisponiblePreview() {
    SesionDeEjemplo(SesionUiState.NoDisponible)
}
