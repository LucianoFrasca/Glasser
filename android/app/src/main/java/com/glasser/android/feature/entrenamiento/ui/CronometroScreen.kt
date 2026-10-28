package com.glasser.android.feature.entrenamiento.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassNumeralDisplay
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassProgressBar
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso
import com.glasser.android.feature.entrenamiento.domain.LimitesDescanso
import com.glasser.android.feature.rutinas.ui.descansoCorto
import com.glasser.android.feature.rutinas.ui.descansoHablado
import com.glasser.android.feature.rutinas.ui.rememberAvisoDeMovimiento
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.launch

/**
 * Cronómetro de descanso (spec §7): se abre solo al guardar una serie. [onVolver] vuelve a Sesión (omitir,
 * deshacer o descanso que ya no existe) y [onRegistrarSerie] abre Registrar serie de la serie que sigue. Atrás
 * del sistema vuelve a Sesión sin detener el descanso.
 */
@Composable
fun CronometroScreen(
    onVolver: () -> Unit,
    onRegistrarSerie: (ejercicioRutinaId: String) -> Unit,
    viewModel: CronometroViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val avisarAlLector = rememberAvisoDeMovimiento(haptic)
    val avisos = rememberAvisosDelSistema()
    val alVolver by rememberUpdatedState(onVolver)
    val alRegistrar by rememberUpdatedState(onRegistrarSerie)

    // La pantalla queda encendida mientras el descanso corre; terminado, ya no hace falta.
    val contenido = state as? CronometroUiState.Contenido
    if (contenido != null && contenido.fase != FaseDeDescanso.TERMINADO) MantenerPantallaEncendida()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPantallaVisible() }

    // "Quedan 10 segundos" se dice una sola vez, al verlo pasar a "Ya casi"; el texto visible no lo repite (spec 7.9).
    val fase = contenido?.fase
    var faseAnterior by remember { mutableStateOf<FaseDeDescanso?>(null) }
    LaunchedEffect(fase) {
        if (fase == FaseDeDescanso.POR_TERMINAR && faseAnterior == FaseDeDescanso.CORRIENDO) {
            @Suppress("DEPRECATION")
            view.announceForAccessibility(resources.getString(R.string.entrenamiento_cronometro_aviso_por_terminar))
        }
        faseAnterior = fase
    }

    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                EventoDeCronometro.Volver -> alVolver()
                is EventoDeCronometro.AbrirRegistrarSerie -> alRegistrar(evento.ejercicioRutinaId)
                is EventoDeCronometro.SerieDeshecha -> {
                    avisarAlLector(resources.getString(R.string.entrenamiento_serie_deshecha, evento.numero))
                    alVolver()
                }
                EventoDeCronometro.NoSePuedeDeshacer -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.entrenamiento_deshacer_no_se_puede))
                }
                EventoDeCronometro.TerminoEnVivo -> haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
    }

    CronometroContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onSumar30s = {
            // Tic leve: confirma el toque sin sonido.
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.onSumar30s()
        },
        onOmitir = viewModel::onOmitir,
        onRegistrarSerie = viewModel::onRegistrarSerie,
        onDeshacer = viewModel::onDeshacer,
        avisos = avisos,
        onActivarAvisoPuntual = context::abrirAjustesDeAvisoPuntual,
    )
}

@Composable
fun CronometroContent(
    state: CronometroUiState,
    snackbarHostState: SnackbarHostState,
    onSumar30s: () -> Unit,
    onOmitir: () -> Unit,
    onRegistrarSerie: () -> Unit,
    onDeshacer: () -> Unit,
    avisos: AvisosDelSistema = AvisosDelSistema(),
    onActivarAvisoPuntual: () -> Unit = {},
) {
    val contenido = state as? CronometroUiState.Contenido
    // Con fuente grande el pie no puede cargar tres botones y el aviso de Deshacer: lo secundario va al scroll (D-69).
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE

    GlassScreen(
        gradient = GlassGradient.Training,
        topBar = { GlassTopBar(title = stringResource(R.string.entrenamiento_cronometro_titulo)) },
        bottomBar = {
            Column {
                if (contenido?.deshacer != null) AvisoDeSerieGuardada(contenido.deshacer, onDeshacer)
                SnackbarHost(hostState = snackbarHostState) { data ->
                    AvisoDeSerie(
                        mensaje = data.visuals.message,
                        accion = null,
                        descripcionDeLaAccion = null,
                        onAccion = {},
                    )
                }
                if (contenido != null) {
                    PieDeAccionPrimaria {
                        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                            if (!fuenteGrande) AccionesSecundarias(contenido, onSumar30s, onOmitir)
                            BotonRegistrarSerie(contenido.siguiente, onRegistrarSerie)
                        }
                    }
                }
            }
        },
    ) {
        if (contenido != null) {
            Cuerpo(
                contenido = contenido,
                avisos = avisos,
                onActivarAvisoPuntual = onActivarAvisoPuntual,
                onDeshacer = onDeshacer,
                accionesSecundarias = if (fuenteGrande) {
                    { AccionesSecundarias(contenido, onSumar30s, onOmitir) }
                } else {
                    null
                },
            )
        }
    }
}

/** "Serie guardada · Deshacer": se ve mientras dure la ventana real de 10 s y se anuncia una sola vez (spec 7.7). */
@Composable
private fun AvisoDeSerieGuardada(deshacer: DeshacerDisponible, onDeshacer: () -> Unit) {
    AvisoDeSerie(
        mensaje = stringResource(R.string.entrenamiento_serie_guardada),
        accion = stringResource(R.string.entrenamiento_deshacer),
        descripcionDeLaAccion = stringResource(R.string.entrenamiento_deshacer_cd, deshacer.numero, deshacer.ejercicioNombre),
        onAccion = onDeshacer,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Lo que se lee de reojo: la serie recién registrada, el estado, el tiempo con su barra y lo que sigue. Con
 * [accionesSecundarias] (fuente grande) las acciones cierran el scroll.
 */
@Composable
private fun Cuerpo(
    contenido: CronometroUiState.Contenido,
    avisos: AvisosDelSistema,
    onActivarAvisoPuntual: () -> Unit,
    onDeshacer: () -> Unit,
    accionesSecundarias: (@Composable () -> Unit)?,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val numeroDeLaSiguiente = contenido.siguiente.numero
    val sinTotal = contenido.siguiente.sinTotal
    val textoDeEstado = when (contenido.fase) {
        FaseDeDescanso.CORRIENDO -> stringResource(R.string.entrenamiento_cronometro_estado_corriendo)
        FaseDeDescanso.POR_TERMINAR -> stringResource(R.string.entrenamiento_cronometro_estado_por_terminar)
        FaseDeDescanso.TERMINADO -> if (sinTotal) {
            stringResource(R.string.entrenamiento_cronometro_listo_extra)
        } else {
            stringResource(R.string.entrenamiento_cronometro_estado_terminado, numeroDeLaSiguiente)
        }
    }
    // El estado es región viva y se anuncia al cambiar: "Descansá" y "Descanso terminado, seguí con la serie k". "Ya
    // casi" no lo es: "Quedan 10 segundos" sale una sola vez como anuncio puntual (CronometroScreen) y el texto
    // visible conserva su descripción natural. El tiempo, que cambia cada segundo, no se lee solo (spec 7.9).
    val anuncioDeTerminado = if (sinTotal) {
        stringResource(R.string.entrenamiento_cronometro_listo_extra_cd)
    } else {
        stringResource(R.string.entrenamiento_cronometro_aviso_terminado, numeroDeLaSiguiente)
    }
    val colorDelEstado = if (contenido.fase == FaseDeDescanso.CORRIENDO) colors.textPrimary else MaterialTheme.colorScheme.primary
    val accionDeTiempoExacto = rememberAccionDeTiempoExacto(contenido.restanteSegundos)
    val etiquetaDeDeshacer = contenido.deshacer?.let {
        stringResource(R.string.entrenamiento_deshacer_cd, it.numero, it.ejercicioNombre)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GlassSpacing.s),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.xxl),
    ) {
        // Mientras dura la ventana, "Deshacer" también se ofrece acá como acción de TalkBack (como en Sesión).
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {
                if (etiquetaDeDeshacer != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(etiquetaDeDeshacer) {
                            onDeshacer()
                            true
                        },
                    )
                }
            },
        ) {
            Text(
                text = stringResource(R.string.entrenamiento_cronometro_serie_registrada, contenido.serie.numero),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = resources.detalleDeLaSerie(contenido.serie),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            Text(
                text = textoDeEstado,
                style = MaterialTheme.typography.titleLarge,
                color = colorDelEstado,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    if (contenido.fase == FaseDeDescanso.TERMINADO) contentDescription = anuncioDeTerminado
                    if (contenido.fase != FaseDeDescanso.POR_TERMINAR) liveRegion = LiveRegionMode.Polite
                },
            )
            // La descripción cambia cada 10 s y no cada segundo; el valor exacto se pide con una acción.
            GlassNumeralDisplay(
                text = formatearCronometro(contenido.restanteSegundos),
                color = colorDelEstado,
                modifier = Modifier.semantics {
                    contentDescription = resources.descripcionDelRestante(
                        segundos = contenido.restanteSegundos,
                        aproximada = R.string.entrenamiento_cronometro_tiempo_aproximado_cd,
                        poco = R.string.entrenamiento_cronometro_tiempo_poco_cd,
                        exacta = R.string.entrenamiento_cronometro_tiempo_cd,
                    )
                    customActions = listOf(accionDeTiempoExacto)
                },
            )
            // Decorativa: el tiempo y el total ya dicen lo mismo, y una barra que cambia por segundo se releería.
            GlassProgressBar(
                progress = contenido.progreso,
                stateDescription = null,
                height = GlassSpacing.s,
            )
            Text(
                text = stringResource(R.string.entrenamiento_cronometro_total, resources.descansoCorto(contenido.totalSegundos)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.semantics {
                    contentDescription = resources.getString(
                        R.string.entrenamiento_cronometro_total,
                        resources.descansoHablado(contenido.totalSegundos),
                    )
                },
            )
        }
        Siguiente(contenido.siguiente)
        AvisosDelAviso(avisos, onActivarAvisoPuntual)
        accionesSecundarias?.invoke()
    }
}

/** "Siguiente: Serie 3 de 4" y el ejercicio; si cambia de ejercicio, al revés (spec 7.8). Un solo texto para TalkBack. */
@Composable
private fun Siguiente(siguiente: SiguienteDelCronometro) {
    val colors = GlasserTheme.colors
    val de = siguiente.de
    val (principal, secundario) = when {
        // Un extra no tiene "de {n}": "Siguiente: Serie 2 (extra)" y el ejercicio.
        de == null -> stringResource(R.string.entrenamiento_cronometro_siguiente_extra, siguiente.numero) to
            siguiente.ejercicioNombre
        siguiente.cambiaDeEjercicio ->
            stringResource(R.string.entrenamiento_cronometro_siguiente_ejercicio, siguiente.ejercicioNombre) to
                stringResource(R.string.entrenamiento_cronometro_serie_de, siguiente.numero, de)
        else -> stringResource(R.string.entrenamiento_cronometro_siguiente_serie, siguiente.numero, de) to
            siguiente.ejercicioNombre
    }
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = principal, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        Text(text = secundario, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        if (siguiente.sinTotal) {
            Text(
                text = stringResource(R.string.entrenamiento_cronometro_sin_siguiente_ayuda),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * Lo que el sistema le impide al aviso de fin (D-88 y D-90), en líneas chicas que no bloquean nada: sin
 * permiso de notificaciones, que se activa en Ajustes; sin alarma exacta, una acción que abre esa pantalla.
 */
@Composable
private fun AvisosDelAviso(avisos: AvisosDelSistema, onActivarAvisoPuntual: () -> Unit) {
    val colors = GlasserTheme.colors
    if (!avisos.notificacionesDenegadas && !avisos.faltaAvisoPuntual) return
    Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
        if (avisos.notificacionesDenegadas) {
            Text(
                text = stringResource(R.string.entrenamiento_cronometro_avisos_denegados),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        if (avisos.faltaAvisoPuntual) {
            Text(
                text = stringResource(R.string.entrenamiento_cronometro_aviso_puntual),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_cronometro_aviso_puntual_accion),
                onClick = onActivarAvisoPuntual,
                tone = GlassTextButtonTone.Accent,
            )
        }
    }
}

/**
 * "+30 s" y "Omitir descanso" en una fila que reparte el ancho (cada área mide ≥ 48 dp y pasan a dos filas si no
 * entran). Terminado, "Omitir descanso" desaparece. Con "+30 s" deshabilitado por el tope, el motivo se lee.
 */
@Composable
private fun AccionesSecundarias(
    contenido: CronometroUiState.Contenido,
    onSumar30s: () -> Unit,
    onOmitir: () -> Unit,
) {
    val descripcionDeSumar = stringResource(R.string.entrenamiento_cronometro_sumar_cd)
    val enElMaximo = contenido.restanteSegundos >= LimitesDescanso.TOPE_PARA_SUMAR.seconds
    val motivoDelMaximo = stringResource(R.string.entrenamiento_cronometro_sumar_maximo)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
    ) {
        GlassCompactButton(
            text = stringResource(R.string.entrenamiento_cronometro_sumar),
            onClick = onSumar30s,
            enabled = contenido.puedeSumar30s,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = descripcionDeSumar
                    if (!contenido.puedeSumar30s && enElMaximo) stateDescription = motivoDelMaximo
                },
        )
        if (contenido.fase != FaseDeDescanso.TERMINADO) {
            GlassCompactButton(
                text = stringResource(R.string.entrenamiento_cronometro_omitir),
                onClick = onOmitir,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** "Registrar serie {k}" al pie, en la zona del pulgar, a ancho completo. */
@Composable
private fun BotonRegistrarSerie(siguiente: SiguienteDelCronometro, onRegistrarSerie: () -> Unit) {
    val descripcion = stringResource(
        R.string.entrenamiento_sesion_registrar_serie_cd,
        siguiente.numero,
        siguiente.ejercicioNombre,
    )
    GlassPrimaryButton(
        text = if (siguiente.sinTotal) {
            stringResource(R.string.entrenamiento_cronometro_registrar_extra, siguiente.numero)
        } else {
            stringResource(R.string.entrenamiento_sesion_registrar_serie, siguiente.numero)
        },
        onClick = onRegistrarSerie,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    )
}


/** "Press de banca · 60 kg × 9" y, si lo cargó, " · RIR 2". */
private fun Resources.detalleDeLaSerie(serie: SerieRegistradaEnDescanso): String {
    val base = getString(
        R.string.entrenamiento_cronometro_serie_detalle,
        serie.ejercicioNombre,
        formatearPeso(serie.pesoCentesimasKg),
        serie.repeticiones,
    )
    return serie.rir?.let { getString(R.string.entrenamiento_serie_fila_rir, base, it) } ?: base
}

private fun contenidoDeEjemplo(
    fase: FaseDeDescanso = FaseDeDescanso.CORRIENDO,
    restanteSegundos: Int = 72,
    deshacer: DeshacerDisponible? = null,
) = CronometroUiState.Contenido(
    serie = SerieRegistradaEnDescanso(2, "Press de banca plano con barra", 6_000, 9, 2),
    fase = fase,
    restanteSegundos = restanteSegundos,
    progreso = 1f - restanteSegundos / 90f,
    totalSegundos = 90,
    puedeSumar30s = true,
    siguiente = SiguienteDelCronometro("er-1", "Press de banca plano con barra", numero = 3, de = 4, cambiaDeEjercicio = false),
    deshacer = deshacer,
)

@Preview(name = "Cronómetro — corriendo", widthDp = 360, heightDp = 720)
@Composable
private fun CronometroCorriendoPreview() {
    GlasserTheme {
        CronometroContent(
            state = contenidoDeEjemplo(deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", 2)),
            snackbarHostState = remember { SnackbarHostState() },
            onSumar30s = {},
            onOmitir = {},
            onRegistrarSerie = {},
            onDeshacer = {},
        )
    }
}

@Preview(name = "Cronómetro — terminado", widthDp = 360, heightDp = 720)
@Composable
private fun CronometroTerminadoPreview() {
    GlasserTheme {
        CronometroContent(
            state = contenidoDeEjemplo(fase = FaseDeDescanso.TERMINADO, restanteSegundos = 0),
            snackbarHostState = remember { SnackbarHostState() },
            onSumar30s = {},
            onOmitir = {},
            onRegistrarSerie = {},
            onDeshacer = {},
        )
    }
}

/** Peor caso: 320 x 568 dp con fuente al 200 %, el aviso de Deshacer a la vista y los dos avisos del sistema. */
@Preview(name = "Cronómetro — fuente 200 % a 320 x 568 dp", widthDp = 320, heightDp = 568, fontScale = 2f)
@Composable
private fun CronometroFuenteGrandePreview() {
    GlasserTheme {
        CronometroContent(
            state = contenidoDeEjemplo(
                fase = FaseDeDescanso.POR_TERMINAR,
                restanteSegundos = 10,
                deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", 2),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSumar30s = {},
            onOmitir = {},
            onRegistrarSerie = {},
            onDeshacer = {},
            avisos = AvisosDelSistema(notificacionesDenegadas = true, faltaAvisoPuntual = true),
        )
    }
}

@Preview(name = "Cronómetro — extra sin nada pendiente", widthDp = 360, heightDp = 720)
@Composable
private fun CronometroExtraPreview() {
    GlasserTheme {
        CronometroContent(
            state = contenidoDeEjemplo(fase = FaseDeDescanso.TERMINADO, restanteSegundos = 0).copy(
                serie = SerieRegistradaEnDescanso(1, "Face pull", 1_500, 12, null),
                siguiente = SiguienteDelCronometro("x-1", "Face pull", numero = 2, de = null, cambiaDeEjercicio = false),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSumar30s = {},
            onOmitir = {},
            onRegistrarSerie = {},
            onDeshacer = {},
        )
    }
}

/** Peor caso del extra: 320 x 568 dp con fuente al 200 %, descanso terminado y sin nada pendiente. */
@Preview(name = "Cronómetro — extra, fuente 200 % a 320 x 568 dp", widthDp = 320, heightDp = 568, fontScale = 2f)
@Composable
private fun CronometroExtraFuenteGrandePreview() {
    GlasserTheme {
        CronometroContent(
            state = contenidoDeEjemplo(fase = FaseDeDescanso.TERMINADO, restanteSegundos = 0).copy(
                serie = SerieRegistradaEnDescanso(1, "Face pull", 1_500, 12, null),
                siguiente = SiguienteDelCronometro("x-1", "Face pull", numero = 2, de = null, cambiaDeEjercicio = false),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSumar30s = {},
            onOmitir = {},
            onRegistrarSerie = {},
            onDeshacer = {},
        )
    }
}
