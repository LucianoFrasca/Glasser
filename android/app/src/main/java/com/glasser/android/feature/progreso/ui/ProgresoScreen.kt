package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassPreviewSurface
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.core.designsystem.components.WeightLineChart
import com.glasser.android.feature.entrenamiento.ui.BarraDeNavegacionAlumno
import com.glasser.android.feature.entrenamiento.ui.DestinoAlumno
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Pantalla Progreso del alumno (docs/diseno/progreso.md 4.1 y 6.1): el peso actual y cuánto cambió, el historial con su
 * línea, las fotos y las dos acciones. Lee siempre de Room y nunca espera a la red. [onIrAHoy], [onIrAEntrenar], [onIrAPerfil] y
 * [onIrANutricion] cambian de pestaña; [onRegistrarPeso] abre Registrar peso (con el día a cambiar, o `null` para uno nuevo);
 * [aviso] es lo que dejó Registrar peso o Nueva foto al volver, y [onAvisoMostrado] lo da por leído.
 */
@Composable
fun ProgresoScreen(
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAPerfil: () -> Unit,
    onRegistrarPeso: (dia: LocalDate?) -> Unit,
    onSacarFoto: () -> Unit,
    onVerTodas: () -> Unit,
    onAbrirFoto: (fotoId: String) -> Unit,
    onRevisarConsentimiento: () -> Unit,
    aviso: AvisoDeProgreso?,
    onAvisoMostrado: () -> Unit,
    viewModel: ProgresoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val haptic = LocalHapticFeedback.current
    val alMostrarAviso by rememberUpdatedState(onAvisoMostrado)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPantallaVisible() }
    LaunchedEffect(aviso) {
        if (aviso == null) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        alMostrarAviso()
        snackbarHostState.currentSnackbarData?.dismiss()
        launch {
            snackbarHostState.showSnackbar(
                resources.getString(
                    when (aviso) {
                        AvisoDeProgreso.PESO_GUARDADO -> R.string.progreso_peso_guardado
                        AvisoDeProgreso.PESO_GUARDADO_SIN_CONEXION -> R.string.progreso_peso_guardado_sin_conexion
                        AvisoDeProgreso.FOTO_GUARDADA -> R.string.progreso_foto_guardada
                        AvisoDeProgreso.FOTO_GUARDADA_SIN_CONEXION -> R.string.progreso_foto_guardada_sin_conexion
                    },
                ),
            )
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            snackbarHostState.currentSnackbarData?.dismiss()
            launch {
                snackbarHostState.showSnackbar(
                    resources.getString(
                        when (evento) {
                            EventoDeProgreso.PesoBorrado -> R.string.progreso_peso_borrado
                            EventoDeProgreso.SinConexionParaBorrar -> R.string.progreso_borrar_sin_conexion
                            EventoDeProgreso.NoSePudoBorrar -> R.string.progreso_borrar_error
                        },
                    ),
                )
            }
        }
    }

    ProgresoContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAHoy = onIrAHoy,
        onIrAEntrenar = onIrAEntrenar,
        onIrANutricion = onIrANutricion,
        onIrAPerfil = onIrAPerfil,
        onRegistrarPeso = onRegistrarPeso,
        onSacarFoto = onSacarFoto,
        onVerTodas = onVerTodas,
        onAbrirFoto = onAbrirFoto,
        onRevisarConsentimiento = onRevisarConsentimiento,
        onBorrarPeso = viewModel::onBorrarPeso,
        onReintentar = viewModel::onReintentar,
    )
}

@Composable
fun ProgresoContent(
    state: ProgresoUiState,
    snackbarHostState: SnackbarHostState,
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAPerfil: () -> Unit,
    onRegistrarPeso: (dia: LocalDate?) -> Unit,
    onSacarFoto: () -> Unit,
    onVerTodas: () -> Unit,
    onAbrirFoto: (fotoId: String) -> Unit,
    onRevisarConsentimiento: () -> Unit,
    onBorrarPeso: (dia: LocalDate) -> Unit,
    onReintentar: () -> Unit,
) {
    // Los diálogos guardan el día como número de día de época: es lo que sobrevive a girar la pantalla.
    var detalleDe by rememberSaveable { mutableStateOf<Long?>(null) }
    var borrarDe by rememberSaveable { mutableStateOf<Long?>(null) }
    var historialCompleto by rememberSaveable { mutableStateOf(false) }
    val conDatos = !state.cargando && !state.errorDeLectura && !state.esqueleto
    val mostrandoContenido = conDatos && !state.vacio
    // Con la fuente grande el pie no se fija: scrollea con el contenido para no tapar nada (progreso.md 9). Sin nada cargado
    // también va en el pie, en la zona del pulgar.
    val pieFijo = conDatos && LocalDensity.current.fontScale < ESCALA_DE_FUENTE_GRANDE

    GlassScreen(
        topBar = { GlassTopBar(title = stringResource(R.string.progreso_titulo)) },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState, modifier = Modifier.padding(horizontal = GlassSpacing.m))
                if (pieFijo) PieDeAccionPrimaria { BotonRegistrarPeso(onClick = { onRegistrarPeso(null) }) }
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.PROGRESO,
                    onIrAHoy = onIrAHoy,
                    onIrAEntrenar = onIrAEntrenar,
                    onIrANutricion = onIrANutricion,
                    onIrAProgreso = {},
                    onIrAPerfil = onIrAPerfil,
                )
            }
        },
        scrollable = mostrandoContenido,
    ) {
        when {
            // Mientras Room no responde no se dibuja nada: ni spinner ni un "vacío" falso (spec 6.1).
            state.cargando -> Unit
            state.errorDeLectura -> ErrorDeLectura(onReintentar)
            state.esqueleto -> EsqueletoDeCarga()
            state.vacio -> ProgresoVacio(
                sinConsentimiento = state.sinConsentimiento,
                conBotonPrimario = !pieFijo,
                onRegistrarPeso = { onRegistrarPeso(null) },
                onSacarFoto = onSacarFoto,
                onRevisarConsentimiento = onRevisarConsentimiento,
            )
            else -> {
                TarjetaDePeso(state)
                Spacer(Modifier.height(GlassSpacing.s))
                EstadoDeSincronizacion(state)
                if (state.peso.historial.isNotEmpty()) {
                    Spacer(Modifier.height(GlassSpacing.s))
                    HistorialDePeso(
                        peso = state.peso,
                        hoy = state.hoy,
                        marcados = state.marcadosSinEnviar,
                        borrando = state.borrando,
                        completo = historialCompleto,
                        onAlternarCompleto = { historialCompleto = !historialCompleto },
                        onAbrir = { detalleDe = it.fecha.toEpochDay() },
                    )
                }
                Spacer(Modifier.height(GlassSpacing.s))
                if (state.sinConsentimiento) {
                    TarjetaSinConsentimiento(onRevisarConsentimiento)
                } else {
                    SeccionDeFotos(state.fotos, state.marcadosSinEnviar, onSacarFoto = onSacarFoto, onVerTodas = onVerTodas, onAbrirFoto = onAbrirFoto)
                }
                if (!pieFijo) {
                    Spacer(Modifier.height(GlassSpacing.s))
                    BotonRegistrarPeso(onClick = { onRegistrarPeso(null) })
                    Spacer(Modifier.height(GlassSpacing.s))
                }
            }
        }
    }

    val detalle = detalleDe?.let { dia -> state.peso.historial.firstOrNull { it.fecha.toEpochDay() == dia } }
    if (detalle != null) {
        DetalleDelPeso(
            peso = detalle,
            onCambiar = {
                detalleDe = null
                onRegistrarPeso(detalle.fecha)
            },
            onBorrar = {
                detalleDe = null
                borrarDe = detalle.fecha.toEpochDay()
            },
            onCerrar = { detalleDe = null },
        )
    }
    val porBorrar = borrarDe?.let { dia -> state.peso.historial.firstOrNull { it.fecha.toEpochDay() == dia } }
    if (porBorrar != null) {
        DialogoBorrarPeso(
            peso = porBorrar,
            sinConexion = state.sinConexion,
            onCancelar = { borrarDe = null },
            onConfirmar = {
                borrarDe = null
                onBorrarPeso(porBorrar.fecha)
            },
        )
    }
}

@Composable
private fun BotonRegistrarPeso(onClick: () -> Unit) {
    GlassPrimaryButton(text = stringResource(R.string.progreso_registrar_peso), onClick = onClick)
}

/** Lo que se ve con un error de lectura local (raro): el mensaje y "Reintentar". */
@Composable
private fun ErrorDeLectura(onReintentar: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
        GlassErrorBanner(message = stringResource(R.string.progreso_error_lectura))
        GlassTextButton(text = stringResource(R.string.progreso_reintentar), onClick = onReintentar, tone = GlassTextButtonTone.Accent)
    }
}

/**
 * Sin pesos ni fotos: una tarjeta con las acciones (spec 6.1). "Registrá tu peso" va en el pie fijo, en la zona del pulgar; con la
 * fuente grande el pie no se fija y el botón vive en la tarjeta ([conBotonPrimario]). Sin consentimiento, "Sacá una foto" se
 * reemplaza por el aviso de consentimiento.
 */
@Composable
private fun ProgresoVacio(
    sinConsentimiento: Boolean,
    conBotonPrimario: Boolean,
    onRegistrarPeso: () -> Unit,
    onSacarFoto: () -> Unit,
    onRevisarConsentimiento: () -> Unit,
) {
    val colors = GlasserTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.progreso_vacio_titulo),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.progreso_vacio_cuerpo),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            if (conBotonPrimario) {
                Spacer(Modifier.height(GlassSpacing.s))
                GlassPrimaryButton(text = stringResource(R.string.progreso_registrar_peso), onClick = onRegistrarPeso)
            }
            if (!sinConsentimiento) {
                Spacer(Modifier.height(GlassSpacing.s))
                GlassCompactButton(
                    text = stringResource(R.string.progreso_sacar_foto),
                    onClick = onSacarFoto,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (sinConsentimiento) TarjetaSinConsentimiento(onRevisarConsentimiento)
    }
}

/** El aviso de consentimiento que reemplaza a las fotos: sin él no se abre la cámara ni la galería (spec 6.3). */
@Composable
private fun TarjetaSinConsentimiento(onRevisar: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.progreso_consentimiento_titulo),
            style = MaterialTheme.typography.titleMedium,
            color = GlasserTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(R.string.progreso_consentimiento_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        GlassCompactButton(
            text = stringResource(R.string.progreso_consentimiento_boton),
            onClick = onRevisar,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Lo que se ve en la primera carga con Room vacío mientras responde la red (tope de 10 s): tres bloques, sin alturas fijas de texto. */
@Composable
private fun EsqueletoDeCarga() {
    val descripcion = stringResource(R.string.progreso_cargando)
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = descripcion
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(GlasserTheme.colors.glassNormal, MaterialTheme.shapes.medium),
            )
        }
    }
}

/** El peso actual, cuándo se registró y cuánto cambió (spec 4.1). Con un solo peso, "Es tu primer registro". */
@Composable
private fun TarjetaDePeso(state: ProgresoUiState) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val peso = state.peso
    val actual = peso.actual
    val desdeElInicio = peso.variacionDesdeInicioDecimas?.let(resources::variacionDesdeElInicio)
    val desdeLaAnterior = peso.variacionDesdeAnteriorDecimas?.let(resources::variacionDesdeLaAnterior)
    val descripcion = if (actual == null) {
        stringResource(R.string.progreso_sin_peso)
    } else {
        listOfNotNull(
            resources.getString(
                R.string.progreso_peso_actual_cd,
                formatearKg(actual.decimasKg),
                resources.registradoEl(actual.fecha, state.hoy).enMinuscula(),
            ),
            desdeElInicio?.enMinuscula(),
            desdeLaAnterior?.enMinuscula(),
        ).joinToString(", ")
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = descripcion }) {
            if (actual == null) {
                Text(
                    text = stringResource(R.string.progreso_sin_peso),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                )
            } else {
                Text(
                    text = stringResource(R.string.progreso_peso_actual),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Text(
                    text = stringResource(R.string.progreso_kg_valor, formatearKg(actual.decimasKg)),
                    style = GlasserTheme.typography.numeralLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = resources.registradoEl(actual.fecha, state.hoy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(GlassSpacing.s))
                if (desdeElInicio == null || desdeLaAnterior == null) {
                    Text(
                        text = stringResource(R.string.progreso_primer_registro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    Variacion(desdeElInicio, peso.variacionDesdeInicioDecimas ?: 0)
                    Variacion(desdeLaAnterior, peso.variacionDesdeAnteriorDecimas ?: 0)
                }
            }
        }
    }
}

/** Una variación con su flecha: el texto ya dice si subió o bajó, la flecha no es lo único que lo dice. */
@Composable
private fun Variacion(texto: String, decimas: Int) {
    val icono = when {
        decimas < 0 -> R.drawable.ic_arrow_down
        decimas > 0 -> R.drawable.ic_arrow_up
        else -> null
    }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = GlassSpacing.xs)) {
        if (icono != null) {
            GlassIcon(icon = icono, tint = GlasserTheme.colors.textPrimary, size = 16.dp, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(GlassSpacing.xs))
        } else {
            Spacer(Modifier.width(20.dp))
        }
        Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = GlasserTheme.colors.textPrimary)
    }
}

/**
 * Los avisos de envío (entrenamiento.md 0.5): con texto, sin color como único portador. Un rechazo definitivo (4xx) va en un banner
 * arriba, sin botones (un 4xx no cambia reintentando), y la fila de sincronización queda debajo: conviven.
 */
@Composable
private fun EstadoDeSincronizacion(state: ProgresoUiState) {
    val rechazadas = state.fotosRechazadas
    val rechazados = state.pesosRechazados
    if (rechazadas > 0 || rechazados > 0) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            if (rechazadas > 0) {
                GlassErrorBanner(message = pluralStringResource(R.plurals.progreso_fotos_rechazadas, rechazadas, rechazadas))
            }
            if (rechazados > 0) {
                GlassErrorBanner(message = pluralStringResource(R.plurals.progreso_pesos_rechazados, rechazados, rechazados))
            }
        }
        Spacer(Modifier.height(GlassSpacing.s))
    }
    val sinEnviar = state.sinEnviar
    // Con rechazos y nada más que decir no hay fila: ya lo dicen los banners (como en Hoy).
    if ((rechazadas > 0 || rechazados > 0) && sinEnviar == 0 && !state.sinConexion) return
    val texto = when {
        state.sinConexion && sinEnviar > 0 ->
            pluralStringResource(R.plurals.progreso_sync_sin_conexion_pendientes, sinEnviar, sinEnviar)
        state.sinConexion -> stringResource(R.string.progreso_sync_sin_conexion)
        sinEnviar > 0 -> pluralStringResource(R.plurals.progreso_sync_pendientes, sinEnviar, sinEnviar)
        else -> stringResource(R.string.progreso_sync_ok)
    }
    val icono = when {
        state.sinConexion -> R.drawable.ic_cloud_off
        sinEnviar > 0 -> R.drawable.ic_arrow_up
        else -> R.drawable.ic_check
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        GlassIcon(icon = icono, tint = GlasserTheme.colors.textSecondary, size = 16.dp)
        Spacer(Modifier.width(GlassSpacing.xs))
        Text(text = texto, style = MaterialTheme.typography.bodySmall, color = GlasserTheme.colors.textSecondary)
    }
}

/**
 * "Historial de peso": la línea (con dos pesos o más) y una fila por día. Muestra los últimos [FILAS_DEL_HISTORIAL] y "Ver todos" los
 * despliega (D-148): no se componen cientos de filas dentro del scroll. Mientras se borra un peso las filas no responden y una
 * barra lo dice.
 */
@Composable
private fun HistorialDePeso(
    peso: ProgresoDePeso,
    hoy: LocalDate,
    marcados: Set<String>,
    borrando: Boolean,
    completo: Boolean,
    onAlternarCompleto: () -> Unit,
    onAbrir: (RegistroDePeso) -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val descripcionDeBorrando = stringResource(R.string.progreso_borrando)
    Text(
        text = stringResource(R.string.progreso_historial_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.padding(vertical = GlassSpacing.s).semantics { heading() },
    )
    if (borrando) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(bottom = GlassSpacing.s).semantics { contentDescription = descripcionDeBorrando },
            color = MaterialTheme.colorScheme.primary,
        )
    }
    val cronologico = peso.historial.asReversed()
    if (cronologico.size >= 2) {
        val primero = cronologico.first()
        val ultimo = cronologico.last()
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            WeightLineChart(
                valores = cronologico.map { it.decimasKg / 10f },
                etiquetaInicial = fechaCorta(primero.fecha),
                etiquetaFinal = fechaCorta(ultimo.fecha),
                descripcion = resources.getString(
                    R.string.progreso_grafico_cd,
                    formatearKg(primero.decimasKg),
                    formatearKg(ultimo.decimasKg),
                    fechaCorta(primero.fecha),
                    fechaCorta(ultimo.fecha),
                ),
            )
        }
        Spacer(Modifier.height(GlassSpacing.s))
    }
    val visibles = if (completo) peso.historial else peso.historial.take(FILAS_DEL_HISTORIAL)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        visibles.forEachIndexed { indice, registro ->
            if (indice > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FilaDePeso(registro.mostradoCon(marcados), hoy, habilitada = !borrando, onClick = { onAbrir(registro) })
        }
    }
    if (peso.historial.size > FILAS_DEL_HISTORIAL) {
        GlassTextButton(
            text = if (completo) {
                stringResource(R.string.progreso_historial_ver_menos)
            } else {
                stringResource(R.string.progreso_historial_ver_todos, peso.historial.size)
            },
            onClick = onAlternarCompleto,
            tone = GlassTextButtonTone.Accent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Una fila del historial (>= 48 dp): el día, el valor y la marca de envío. Con la fuente grande se apilan en vez de truncarse. */
@Composable
private fun FilaDePeso(peso: RegistroDePeso, hoy: LocalDate, habilitada: Boolean, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dia = etiquetaDeDia(peso.fecha, hoy, resources)
    val valor = stringResource(R.string.progreso_kg_valor, formatearKg(peso.decimasKg))
    val marca = resources.marcaDelPeso(peso)
    val descripcion = if (marca == null) {
        resources.getString(R.string.progreso_fila_cd, dia, formatearKg(peso.decimasKg))
    } else {
        resources.getString(R.string.progreso_fila_cd_estado, dia, formatearKg(peso.decimasKg), marca.lowercase())
    }
    val etiquetaDeAccion = stringResource(R.string.progreso_fila_abrir)
    val apilada = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE

    val contenidoDelDia: @Composable (Modifier) -> Unit = { modificador ->
        Column(modifier = modificador) {
            Text(text = dia, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            if (marca != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(
                        icon = if (peso.estado == EstadoDePeso.ERROR) R.drawable.ic_alert else R.drawable.ic_arrow_up,
                        tint = colors.textSecondary,
                        size = 12.dp,
                    )
                    Spacer(Modifier.width(GlassSpacing.xs))
                    Text(text = marca, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                }
            }
        }
    }
    val modificadorDeLaFila = Modifier
        .fillMaxWidth()
        .heightIn(min = GlassSpacing.MinTouchTarget)
        .clickable(enabled = habilitada, role = Role.Button, onClickLabel = etiquetaDeAccion, onClick = onClick)
        .padding(vertical = GlassSpacing.s)
        .clearAndSetSemantics { contentDescription = descripcion }
    if (apilada) {
        Column(modifier = modificadorDeLaFila) {
            contenidoDelDia(Modifier)
            Text(text = valor, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
    } else {
        Row(modifier = modificadorDeLaFila, verticalAlignment = Alignment.CenterVertically) {
            contenidoDelDia(Modifier.weight(1f))
            Text(text = valor, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
    }
}

/** La sección Fotos: el título, la grilla (o el vacío), el aviso de datos de salud y "Sacá una foto" (spec 4.1). */
@Composable
private fun SeccionDeFotos(
    fotos: List<FotoDeProgreso>,
    marcados: Set<String>,
    onSacarFoto: () -> Unit,
    onVerTodas: () -> Unit,
    onAbrirFoto: (String) -> Unit,
) {
    val colors = GlasserTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.progreso_fotos_titulo, fotos.size),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (fotos.size > FOTOS_EN_PROGRESO) {
            GlassTextButton(text = stringResource(R.string.progreso_ver_todas), onClick = onVerTodas, tone = GlassTextButtonTone.Accent)
        }
    }
    if (fotos.isEmpty()) {
        Text(
            text = stringResource(R.string.progreso_sin_fotos),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(vertical = GlassSpacing.s),
        )
    } else {
        GrillaDeFotos(fotos = fotos.take(FOTOS_EN_PROGRESO).map { it.mostradaCon(marcados) }, onAbrirFoto = onAbrirFoto)
    }
    Text(
        text = stringResource(R.string.progreso_aviso_salud),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        modifier = Modifier.padding(vertical = GlassSpacing.s),
    )
    GlassCompactButton(text = stringResource(R.string.progreso_sacar_foto), onClick = onSacarFoto, modifier = Modifier.fillMaxWidth())
}

/** Al tocar una fila: el día, el peso y dos acciones. "Cambiar peso" reemplaza ese día; "Borrar peso" pide confirmación. */
@Composable
private fun DetalleDelPeso(peso: RegistroDePeso, onCambiar: () -> Unit, onBorrar: () -> Unit, onCerrar: () -> Unit) {
    GlassDialog(
        onDismiss = onCerrar,
        titulo = stringResource(R.string.progreso_detalle_titulo, fechaConDia(peso.fecha)),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                Text(
                    text = stringResource(R.string.progreso_kg_valor, formatearKg(peso.decimasKg)),
                    style = GlasserTheme.typography.numeralMedium,
                    color = GlasserTheme.colors.textPrimary,
                )
                GlassCompactButton(
                    text = stringResource(R.string.progreso_detalle_cambiar),
                    onClick = onCambiar,
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassDestructiveButton(text = stringResource(R.string.progreso_detalle_borrar), onClick = onBorrar)
            }
        },
        acciones = { GlassTextButton(text = stringResource(R.string.progreso_detalle_cerrar), onClick = onCerrar) },
    )
}

/** Confirmación de borrar un peso: "Cancelar" es el foco inicial y no hay borrado de un solo toque. */
@Composable
private fun DialogoBorrarPeso(peso: RegistroDePeso, sinConexion: Boolean, onCancelar: () -> Unit, onConfirmar: () -> Unit) {
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.progreso_borrar_peso_titulo),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                Text(
                    text = stringResource(R.string.progreso_borrar_peso_cuerpo, fechaConDia(peso.fecha), formatearKg(peso.decimasKg)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlasserTheme.colors.textSecondary,
                )
                // Se anticipa acá: borrar necesita red y no hace falta confirmar para enterarse (D-147).
                if (sinConexion) {
                    Text(
                        text = stringResource(R.string.progreso_borrar_sin_conexion),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlasserTheme.colors.textPrimary,
                    )
                }
            }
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

// Las previews usan el Content sin estado, como las demás pantallas.

/** Cuántos pesos muestra el historial antes de "Ver todos". */
internal const val FILAS_DEL_HISTORIAL = 30

private val HOY_DE_PRUEBA: LocalDate = LocalDate.of(2026, 10, 30)

private fun pesoDePrueba(dias: Long, decimas: Int, estado: EstadoDePeso = EstadoDePeso.ENVIADO) =
    RegistroDePeso("p$dias", HOY_DE_PRUEBA.minusDays(dias), decimas, estado)

private fun fotoDePrueba(dias: Long, estado: EstadoDeFoto = EstadoDeFoto.SUBIDA) =
    FotoDeProgreso("f$dias", HOY_DE_PRUEBA.minusDays(dias), Instant.EPOCH, null, estado)

@Preview(name = "Progreso con datos", widthDp = 360, heightDp = 900)
@Composable
private fun ProgresoConDatosPreview() {
    GlassPreviewSurface {
        val historial = listOf(pesoDePrueba(0, 725), pesoDePrueba(1, 730), pesoDePrueba(4, 740, EstadoDePeso.PENDIENTE))
        ProgresoContent(
            state = ProgresoUiState(
                hoy = HOY_DE_PRUEBA,
                cargando = false,
                peso = ProgresoDePeso(historial, historial.first(), -15, -5),
                fotos = listOf(fotoDePrueba(0), fotoDePrueba(1, EstadoDeFoto.PENDIENTE_DE_SUBIDA), fotoDePrueba(2)),
            ),
            snackbarHostState = SnackbarHostState(),
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAPerfil = {},
            onRegistrarPeso = {},
            onSacarFoto = {},
            onVerTodas = {},
            onAbrirFoto = {},
            onRevisarConsentimiento = {},
            onBorrarPeso = {},
            onReintentar = {},
        )
    }
}

@Preview(name = "Progreso vacío", widthDp = 360, heightDp = 700)
@Composable
private fun ProgresoVacioPreview() {
    GlassPreviewSurface {
        ProgresoContent(
            state = ProgresoUiState(hoy = HOY_DE_PRUEBA, cargando = false),
            snackbarHostState = SnackbarHostState(),
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAPerfil = {},
            onRegistrarPeso = {},
            onSacarFoto = {},
            onVerTodas = {},
            onAbrirFoto = {},
            onRevisarConsentimiento = {},
            onBorrarPeso = {},
            onReintentar = {},
        )
    }
}
