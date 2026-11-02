package com.glasser.android.feature.nutricion.ui

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassBottomSheet
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DiaBorrador
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")
private const val FECHA_CORTA = "dd/MM/yyyy"
private const val FECHA_HABLADA = "d 'de' MMMM 'de' yyyy"

/** La fecha en la zona del dispositivo (spec 4.8). */
private fun Instant.formateada(patron: String): String =
    DateTimeFormatter.ofPattern(patron, LOCALE_AR).format(atZone(ZoneId.systemDefault()))

/**
 * Pantalla A del constructor: los días del plan. [onSalir] abandona todo el constructor (el borrador se descartó);
 * [onAbrirDia] navega a las comidas del día que el ViewModel dejó abierto; [onGuardado] pasa a la confirmación;
 * [onVolverAAlumnos] sale cuando el alumno ya no está disponible.
 */
@Composable
fun PlanDiasScreen(
    onSalir: () -> Unit,
    onAbrirDia: () -> Unit,
    onGuardado: () -> Unit,
    onVolverAAlumnos: () -> Unit,
    viewModel: ConstructorPlanViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var mostrarDescartar by rememberSaveable { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    AvisosDelPlan(viewModel.eventos, snackbarHostState, viewModel::deshacer)

    LaunchedEffect(viewModel) {
        viewModel.planGuardado.collect {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onGuardado()
        }
    }
    LaunchedEffect(state.guardado) {
        if (state.guardado is EstadoDeGuardadoPlan.Fallo) haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }

    val pedirSalida = {
        when {
            state.guardando -> Unit
            state.hayCambios -> mostrarDescartar = true
            else -> onSalir()
        }
    }
    BackHandler(enabled = state.guardando || (state.hayCambios && !mostrarDescartar)) { pedirSalida() }

    PlanDiasContent(
        state = state,
        snackbarHostState = snackbarHostState,
        mostrarDescartar = mostrarDescartar,
        onVolver = pedirSalida,
        onAgregarDia = viewModel::abrirSelectorParaAgregarDia,
        onElegirDiaParaAgregar = { dia -> if (viewModel.agregarDia(dia)) onAbrirDia() },
        onAbrirDia = { dia ->
            viewModel.abrirDia(dia)
            onAbrirDia()
        },
        onCopiarDia = viewModel::abrirSelectorParaCopiar,
        onAlternarDestino = viewModel::alternarDestinoDeCopia,
        onConfirmarCopia = viewModel::confirmarCopia,
        onCerrarSelector = viewModel::cerrarSelectorDeDia,
        onQuitarDia = viewModel::quitarDia,
        onConfirmarQuitarDia = viewModel::confirmarQuitarDia,
        onCancelarQuitarDia = viewModel::cancelarQuitarDia,
        onSeguirEditando = { mostrarDescartar = false },
        onDescartar = {
            mostrarDescartar = false
            onSalir()
        },
        onGuardar = viewModel::guardar,
        onRecargar = viewModel::recargar,
        onReintentarCarga = viewModel::reintentarCarga,
        onVolverAAlumnos = onVolverAAlumnos,
    )
}

@Composable
fun PlanDiasContent(
    state: ConstructorPlanUiState,
    snackbarHostState: SnackbarHostState,
    mostrarDescartar: Boolean,
    onVolver: () -> Unit,
    onAgregarDia: () -> Unit,
    onElegirDiaParaAgregar: (DiaDeLaSemana) -> Unit,
    onAbrirDia: (DiaDeLaSemana) -> Unit,
    onCopiarDia: (DiaDeLaSemana) -> Unit,
    onAlternarDestino: (DiaDeLaSemana) -> Unit,
    onConfirmarCopia: () -> Unit,
    onCerrarSelector: () -> Unit,
    onQuitarDia: (DiaDeLaSemana) -> Unit,
    onConfirmarQuitarDia: () -> Unit,
    onCancelarQuitarDia: () -> Unit,
    onSeguirEditando: () -> Unit,
    onDescartar: () -> Unit,
    onGuardar: () -> Unit,
    onRecargar: () -> Unit,
    onReintentarCarga: () -> Unit,
    onVolverAAlumnos: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val focoDeAgregar = remember { FocusRequester() }
    val focosDeCopiar = remember { mutableMapOf<DiaDeLaSemana, FocusRequester>() }
    val titulo = state.nombreAlumno?.let { stringResource(R.string.plan_dias_titulo, it) }
        ?: stringResource(R.string.plan_dias_titulo_sin_nombre)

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
        when (val precarga = state.precarga) {
            PrecargaPlan.Cargando -> CargandoConTexto(stringResource(R.string.plan_cargando))
            is PrecargaPlan.Error -> ErrorDeCargaDelPlan(
                sinConexion = precarga.sinConexion,
                nombreAlumno = state.nombreAlumno,
                onReintentar = onReintentarCarga,
            )
            PrecargaPlan.AlumnoNoDisponible -> AlumnoNoDisponibleDelPlan(onVolverAAlumnos)
            PrecargaPlan.Lista -> ContenidoDelPlan(
                state = state,
                focoDeAgregar = focoDeAgregar,
                focosDeCopiar = focosDeCopiar,
                onAgregarDia = onAgregarDia,
                onAbrirDia = onAbrirDia,
                onCopiarDia = onCopiarDia,
                onQuitarDia = onQuitarDia,
                onGuardar = onGuardar,
                onRecargar = onRecargar,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    state.selectorDeDia?.let { selector ->
        when (selector) {
            SelectorDeDia.Agregar -> HojaAgregarDia(state, focoDeAgregar, onElegirDiaParaAgregar, onCerrarSelector)
            is SelectorDeDia.Copiar -> HojaCopiarDia(
                state, selector, focosDeCopiar[selector.origen], onAlternarDestino, onConfirmarCopia, onCerrarSelector,
            )
        }
    }

    val diaPorQuitar = state.diaPorQuitar?.let { state.borrador.dia(it) }
    if (diaPorQuitar != null) {
        val cantidad = diaPorQuitar.comidas.size
        GlassDialog(
            onDismiss = onCancelarQuitarDia,
            titulo = stringResource(R.string.plan_dia_quitar_titulo, resources.nombreDelDia(diaPorQuitar.dia)),
            contenido = {
                Text(
                    text = pluralStringResource(R.plurals.plan_dia_quitar_cuerpo, cantidad, cantidad),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.plan_cancelar), onClick = onCancelarQuitarDia)
                GlassDestructiveButton(
                    text = stringResource(R.string.plan_dia_quitar_confirmar),
                    onClick = onConfirmarQuitarDia,
                    modifier = Modifier,
                )
            },
        )
    }

    if (mostrarDescartar) {
        GlassDialog(
            onDismiss = onSeguirEditando,
            titulo = stringResource(R.string.plan_descartar_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.plan_descartar_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.plan_descartar_seguir), onClick = onSeguirEditando)
                GlassDestructiveButton(
                    text = stringResource(R.string.plan_descartar_confirmar),
                    onClick = onDescartar,
                    modifier = Modifier,
                )
            },
        )
    }
}

@Composable
private fun ContenidoDelPlan(
    state: ConstructorPlanUiState,
    focoDeAgregar: FocusRequester,
    focosDeCopiar: MutableMap<DiaDeLaSemana, FocusRequester>,
    onAgregarDia: () -> Unit,
    onAbrirDia: (DiaDeLaSemana) -> Unit,
    onCopiarDia: (DiaDeLaSemana) -> Unit,
    onQuitarDia: (DiaDeLaSemana) -> Unit,
    onGuardar: () -> Unit,
    onRecargar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dias = state.borrador.dias
    val editable = !state.guardando
    val diasMarcados = state.diasConProblema

    val vigente = state.versionVigente
    val desde = state.vigenteDesde
    if (vigente != null && desde != null) {
        val descripcion = stringResource(R.string.plan_version_vigente_cd, vigente, desde.formateada(FECHA_HABLADA))
        Text(
            text = stringResource(R.string.plan_version_vigente, vigente, desde.formateada(FECHA_CORTA)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.semantics { contentDescription = descripcion },
        )
    }
    Text(
        text = resumenDelBorrador(state),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(GlassSpacing.m))

    if (state.conflicto) {
        AvisoDeConflicto(recargando = state.recargando, errorDeRecarga = state.errorDeRecarga, onRecargar = onRecargar)
        Spacer(Modifier.height(GlassSpacing.m))
    }

    if (dias.isEmpty()) {
        DiasVacio(nombreAlumno = state.nombreAlumno, onAgregarDia = onAgregarDia, habilitado = editable, foco = focoDeAgregar)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            dias.forEach { dia ->
                DiaCard(
                    dia = dia,
                    editable = editable,
                    marcado = dia.dia in diasMarcados,
                    focoDeCopiar = remember(dia.dia) { focosDeCopiar.getOrPut(dia.dia) { FocusRequester() } },
                    onAbrir = { onAbrirDia(dia.dia) },
                    onCopiar = { onCopiarDia(dia.dia) },
                    onQuitar = { onQuitarDia(dia.dia) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.l))
        GlassCompactButton(
            text = stringResource(R.string.plan_dias_agregar),
            onClick = onAgregarDia,
            enabled = state.puedeAgregarDia && editable,
            modifier = Modifier.focusRequester(focoDeAgregar),
        )
        if (!state.puedeAgregarDia) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.plan_dias_tope),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }

    AvisoDeFalloDeGuardado(state, resources)

    Spacer(Modifier.height(GlassSpacing.xxl))
    val ayuda = ayudaDeGuardado(state, resources)
    GlassPrimaryButton(
        text = stringResource(R.string.plan_guardar),
        onClick = onGuardar,
        enabled = state.puedeGuardar,
        loading = state.guardando,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { if (!state.puedeGuardar && !state.guardando) stateDescription = ayuda },
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = ayuda,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { if (!state.puedeGuardar && !state.guardando) hideFromAccessibility() },
        textAlign = TextAlign.Center,
    )
}

/**
 * El aviso de lo que falló al guardar (estados 25 y 28): un banner con `liveRegion` Polite: TalkBack lo anuncia al
 * aparecer, sin mover el foco.
 */
@Composable
private fun AvisoDeFalloDeGuardado(state: ConstructorPlanUiState, resources: Resources) {
    val fallo = (state.guardado as? EstadoDeGuardadoPlan.Fallo)?.error ?: return
    val mensaje = when (fallo) {
        ErrorDeGuardadoPlan.SinConexion -> resources.getString(R.string.plan_guardar_error_sin_conexion)
        ErrorDeGuardadoPlan.Generico -> resources.getString(R.string.plan_guardar_error_generico)
        is ErrorDeGuardadoPlan.Validacion -> mensajeDelServidor(fallo, state.borrador, resources)
    }
    Spacer(Modifier.height(GlassSpacing.l))
    GlassErrorBanner(message = mensaje, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun AvisoDeConflicto(recargando: Boolean, errorDeRecarga: Boolean, onRecargar: () -> Unit) {
    val colors = GlasserTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.plan_conflicto_titulo),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.plan_conflicto_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (errorDeRecarga) {
            Spacer(Modifier.height(GlassSpacing.s))
            GlassErrorBanner(message = stringResource(R.string.plan_recargar_error), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(GlassSpacing.m))
        GlassPrimaryButton(
            text = stringResource(R.string.plan_conflicto_recargar),
            onClick = onRecargar,
            loading = recargando,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ErrorDeCargaDelPlan(sinConexion: Boolean, nombreAlumno: String?, onReintentar: () -> Unit) {
    val mensaje = when {
        !sinConexion -> stringResource(R.string.plan_carga_error)
        nombreAlumno != null -> stringResource(R.string.plan_carga_sin_conexion, nombreAlumno)
        else -> stringResource(R.string.plan_carga_sin_conexion_sin_nombre)
    }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Spacer(Modifier.height(GlassSpacing.xxl))
    GlassErrorBanner(message = mensaje, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(GlassSpacing.m))
    GlassTextButton(
        text = stringResource(R.string.plan_carga_reintentar),
        onClick = onReintentar,
        modifier = Modifier.focusRequester(foco),
    )
}

@Composable
private fun AlumnoNoDisponibleDelPlan(onVolverAAlumnos: () -> Unit) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(R.string.plan_alumno_no_disponible_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = stringResource(R.string.plan_alumno_no_disponible_cuerpo),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(R.string.plan_alumno_no_disponible_volver),
        onClick = onVolverAAlumnos,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DiasVacio(nombreAlumno: String?, onAgregarDia: () -> Unit, habilitado: Boolean, foco: FocusRequester) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(R.string.plan_dias_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = if (nombreAlumno != null) {
            stringResource(R.string.plan_dias_vacio_cuerpo, nombreAlumno)
        } else {
            stringResource(R.string.plan_dias_vacio_cuerpo_sin_nombre)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(R.string.plan_dias_agregar),
        onClick = onAgregarDia,
        enabled = habilitado,
        modifier = Modifier.fillMaxWidth().focusRequester(foco),
    )
}

/** Debajo del botón "Guardar plan": la causa del bloqueo o lo que pasa al guardar (spec 8.2). */
private fun ayudaDeGuardado(state: ConstructorPlanUiState, resources: Resources): String =
    when (val ayuda = state.ayudaDeGuardado) {
        is AyudaDeGuardadoPlan.Bloqueado -> resources.getString(
            when (ayuda.causa) {
                BloqueoDeGuardado.Conflicto -> R.string.plan_guardar_ayuda_conflicto
                BloqueoDeGuardado.SinDias -> R.string.plan_guardar_ayuda_sin_dias
                BloqueoDeGuardado.SinComidas -> R.string.plan_guardar_ayuda_sin_comidas
                BloqueoDeGuardado.ComidaIncompleta -> R.string.plan_guardar_ayuda_incompleta
                BloqueoDeGuardado.SinCambios -> R.string.plan_guardar_ayuda_sin_cambios
            },
        )
        AyudaDeGuardadoPlan.PrimeraVersion -> state.nombreAlumno
            ?.let { resources.getString(R.string.plan_guardar_ayuda_primera, it) }
            ?: resources.getString(R.string.plan_guardar_ayuda_primera_sin_nombre)
        is AyudaDeGuardadoPlan.NuevaVersion -> state.nombreAlumno
            ?.let { resources.getString(R.string.plan_guardar_ayuda_version, ayuda.numero, it) }
            ?: resources.getString(R.string.plan_guardar_ayuda_version_sin_nombre, ayuda.numero)
    }

/** Lo que el backend rechazó, con el día y la comida en los términos que ve el coach (spec 10): hasta 3 líneas y "y n más". */
private fun mensajeDelServidor(error: ErrorDeGuardadoPlan.Validacion, borrador: BorradorPlan, resources: Resources): String {
    val lineas = if (error.detalles.isEmpty()) {
        listOfNotNull(error.mensaje.takeIf { it.isNotBlank() })
    } else {
        error.detalles.map { detalle ->
            val dia = detalle.dia
            val comida = dia?.let(borrador::dia)?.comidas?.firstOrNull { it.clave == detalle.comida }?.nombreLimpio?.takeIf { it.isNotEmpty() }
            val lugar = listOfNotNull(dia?.let { resources.nombreDelDia(it) }, comida).joinToString(" · ")
            if (lugar.isEmpty()) detalle.mensaje else resources.getString(R.string.plan_validacion_servidor_linea, lugar, detalle.mensaje)
        }.distinct()
    }
    val visibles = lineas.take(PROBLEMAS_VISIBLES_DEL_PLAN)
    val restantes = lineas.size - visibles.size
    return buildList {
        add(resources.getString(R.string.plan_validacion_titulo))
        addAll(visibles)
        if (restantes > 0) add(resources.getString(R.string.plan_validacion_y_mas, restantes))
    }.joinToString("\n")
}

@Composable
private fun DiaCard(
    dia: DiaBorrador,
    editable: Boolean,
    marcado: Boolean,
    focoDeCopiar: FocusRequester,
    onAbrir: () -> Unit,
    onCopiar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val nombre = resources.nombreDelDia(dia.dia)
    val cantidad = dia.comidas.size
    val cantidadTexto = if (cantidad == 0) {
        stringResource(R.string.plan_dia_sin_comidas)
    } else {
        pluralStringResource(R.plurals.plan_comidas_cantidad, cantidad, cantidad)
    }
    val descCopiar = stringResource(R.string.plan_dia_copiar_cd, nombre)
    val descQuitar = stringResource(R.string.plan_dia_quitar_cd, nombre)
    val revisar = stringResource(R.string.plan_dia_revisar_hablado)
    val descripcion = buildString {
        append(nombre)
        append(", ")
        append(cantidadTexto)
        append(", ")
        append(resources.macrosDelPlanHablados(dia.totales))
        if (marcado) append(", $revisar")
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                // Descripcion larga solo si la tarjeta se puede tocar; deshabilitada se leen sus partes.
                if (editable) {
                    contentDescription = descripcion
                    customActions = listOf(
                        CustomAccessibilityAction(descCopiar) { onCopiar(); true },
                        CustomAccessibilityAction(descQuitar) { onQuitar(); true },
                    )
                }
            },
        onClick = onAbrir,
        enabled = editable,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                Text(
                    text = if (cantidad == 0) {
                        stringResource(R.string.plan_dia_sin_comidas_kcal, centesimasConMiles(dia.totales.kcalCentesimas))
                    } else {
                        stringResource(R.string.plan_dia_comidas_kcal, cantidadTexto, centesimasConMiles(dia.totales.kcalCentesimas))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                if (cantidad > 0) {
                    Text(
                        text = resources.proteinasCarbosGrasas(dia.totales),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                if (marcado) {
                    Spacer(Modifier.height(GlassSpacing.xs))
                    GlassStatusChip(
                        text = stringResource(R.string.plan_dia_revisar),
                        tone = GlassStatusTone.Info,
                        icon = R.drawable.ic_alert,
                    )
                }
            }
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
        Spacer(Modifier.height(GlassSpacing.s))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            GlassCompactButton(
                text = stringResource(R.string.plan_dia_copiar),
                onClick = onCopiar,
                enabled = editable,
                modifier = Modifier.focusRequester(focoDeCopiar).semantics { contentDescription = descCopiar },
            )
            GlassIconButton(
                icon = R.drawable.ic_trash,
                contentDescription = descQuitar,
                onClick = onQuitar,
                enabled = editable,
            )
        }
    }
}

/** Hoja "Elegí un día" (estado 06): solo los días que todavía no están en el plan; tocar uno lo agrega y lo abre. */
@Composable
private fun HojaAgregarDia(
    state: ConstructorPlanUiState,
    devolverFoco: FocusRequester,
    onElegir: (DiaDeLaSemana) -> Unit,
    onCerrar: () -> Unit,
) {
    val resources = rememberResources()
    GlassBottomSheet(
        onDismiss = onCerrar,
        devolverFoco = devolverFoco,
        titulo = stringResource(R.string.plan_agregar_dia_titulo),
        cerrarDescripcion = stringResource(R.string.plan_cerrar_cd),
    ) {
        Text(
            text = stringResource(R.string.plan_agregar_dia_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            state.diasLibres.forEach { dia ->
                FilaSeleccionable(
                    titulo = resources.nombreDelDia(dia),
                    seleccionada = false,
                    onClick = { onElegir(dia) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.s))
    }
}

/** Hoja "Copiar día a…" (estado 08): multiselección de los otros 6 días, con el pie "Copiar a N días". */
@Composable
private fun HojaCopiarDia(
    state: ConstructorPlanUiState,
    selector: SelectorDeDia.Copiar,
    devolverFoco: FocusRequester?,
    onAlternar: (DiaDeLaSemana) -> Unit,
    onConfirmar: () -> Unit,
    onCerrar: () -> Unit,
) {
    val resources = rememberResources()
    val cantidad = selector.elegidos.size
    GlassBottomSheet(
        onDismiss = onCerrar,
        devolverFoco = devolverFoco,
        titulo = stringResource(R.string.plan_copiar_titulo, resources.nombreDelDiaConArticulo(selector.origen)),
        cerrarDescripcion = stringResource(R.string.plan_cerrar_cd),
        pie = {
            GlassPrimaryButton(
                text = if (cantidad == 0) {
                    stringResource(R.string.plan_copiar_confirmar)
                } else {
                    pluralStringResource(R.plurals.plan_copiar_confirmar_cantidad, cantidad, cantidad)
                },
                onClick = onConfirmar,
                enabled = cantidad > 0,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Text(
            text = stringResource(R.string.plan_copiar_cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            DiaDeLaSemana.entries.filter { it != selector.origen }.forEach { destino ->
                val existente = state.borrador.dia(destino)
                val detalle = existente?.comidas?.size?.takeIf { it > 0 }?.let { cantidad ->
                    pluralStringResource(R.plurals.plan_copiar_reemplaza, cantidad, cantidad)
                }
                FilaSeleccionable(
                    titulo = resources.nombreDelDia(destino),
                    detalle = detalle,
                    seleccionada = destino in selector.elegidos,
                    onClick = { onAlternar(destino) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.s))
    }
}

@Composable
private fun PreviewDelPlan(state: ConstructorPlanUiState) {
    GlasserTheme {
        PlanDiasContent(
            state = state,
            snackbarHostState = SnackbarHostState(),
            mostrarDescartar = false,
            onVolver = {},
            onAgregarDia = {},
            onElegirDiaParaAgregar = {},
            onAbrirDia = {},
            onCopiarDia = {},
            onAlternarDestino = {},
            onConfirmarCopia = {},
            onCerrarSelector = {},
            onQuitarDia = {},
            onConfirmarQuitarDia = {},
            onCancelarQuitarDia = {},
            onSeguirEditando = {},
            onDescartar = {},
            onGuardar = {},
            onRecargar = {},
            onReintentarCarga = {},
            onVolverAAlumnos = {},
        )
    }
}

@Preview(name = "Plan - sin días", widthDp = 360, heightDp = 640)
@Composable
private fun PlanDiasVacioPreview() {
    PreviewDelPlan(ConstructorPlanUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaPlan.Lista))
}

@Preview(name = "Plan - cargando", widthDp = 360, heightDp = 640)
@Composable
private fun PlanDiasCargandoPreview() {
    PreviewDelPlan(ConstructorPlanUiState(nombreAlumno = "Tomás Medina"))
}

@Preview(name = "Plan - sin conexión al abrir", widthDp = 360, heightDp = 640)
@Composable
private fun PlanDiasErrorPreview() {
    PreviewDelPlan(ConstructorPlanUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaPlan.Error(sinConexion = true)))
}

@Preview(name = "Plan - con días, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun PlanDiasConDiasPreview() {
    val borrador = BorradorPlan().agregarDia(DiaDeLaSemana.LUNES).agregarComida(DiaDeLaSemana.LUNES, "Desayuno")
        .agregarDia(DiaDeLaSemana.MIERCOLES)
    PreviewDelPlan(
        ConstructorPlanUiState(
            nombreAlumno = "Tomás Medina",
            precarga = PrecargaPlan.Lista,
            borrador = borrador,
            versionVigente = 3,
            vigenteDesde = Instant.parse("2026-10-12T15:00:00Z"),
        ),
    )
}
