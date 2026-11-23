package com.glasser.android.feature.nutricion.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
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
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassProgressBar
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.BarraDeNavegacionAlumno
import com.glasser.android.feature.entrenamiento.ui.DestinoAlumno
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import com.glasser.android.feature.entrenamiento.ui.MarcaDeEnvio
import com.glasser.android.feature.entrenamiento.ui.MensajeConAccion
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.rememberAvisoDeMovimiento
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")

/**
 * Pantalla Nutrición del alumno (docs/diseno/nutricion.md 3): el plan de hoy, la comparativa de macros y
 * "Comí lo asignado" en un toque, con "Deshacer" durante la ventana de la cola. [onIrAHoy] y [onIrAEntrenar] cambian
 * de pestaña; [onCambiar] abre Registrar comida con esa comida.
 */
@Composable
fun NutricionScreen(
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrAPerfil: () -> Unit,
    onCambiar: (comidaPlanificadaId: String) -> Unit,
    viewModel: NutricionViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val haptic = LocalHapticFeedback.current
    val avisarAlLector = rememberAvisoDeMovimiento(haptic)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPantallaVisible() }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is EventoDeNutricion.ComidaRegistrada -> {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    // Un registro nuevo reemplaza al aviso anterior: no queda en cola detrás de sus 10 s.
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch {
                        val resultado = snackbarHostState.showSnackbar(
                            message = resources.avisoDeRegistro(evento.nombre),
                            actionLabel = resources.getString(R.string.nutricion_deshacer),
                            // Long dura 10 s (más con TalkBack): la ventana de deshacer de la cola.
                            duration = SnackbarDuration.Long,
                            withDismissAction = false,
                        )
                        if (resultado == SnackbarResult.ActionPerformed) viewModel.onDeshacer(evento.registroId)
                    }
                }
                EventoDeNutricion.NoSePudoRegistrar -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.nutricion_registrar_error))
                }
                is EventoDeNutricion.ComidaDeshecha ->
                    avisarAlLector(resources.getString(R.string.nutricion_deshecha, evento.nombre))
                EventoDeNutricion.NoSePuedeDeshacer -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.nutricion_deshacer_no_se_puede))
                }
                EventoDeNutricion.SinConexionAlRevisar -> launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.nutricion_snackbar_sin_conexion))
                }
            }
        }
    }

    NutricionContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAHoy = onIrAHoy,
        onIrAEntrenar = onIrAEntrenar,
        onIrAProgreso = onIrAProgreso,
        onIrAPerfil = onIrAPerfil,
        onComiLoAsignado = viewModel::onComiLoAsignado,
        onCambiar = onCambiar,
        onReintentar = viewModel::onReintentar,
    )
}

@Composable
fun NutricionContent(
    state: NutricionUiState,
    snackbarHostState: SnackbarHostState,
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrAPerfil: () -> Unit,
    onComiLoAsignado: (comidaPlanificadaId: String) -> Unit,
    onCambiar: (comidaPlanificadaId: String) -> Unit,
    onReintentar: () -> Unit,
) {
    val plan = state.plan
    // El detalle de una comida registrada es un diálogo y no una ruta (spec 3.6).
    var detalleDe by rememberSaveable { mutableStateOf<String?>(null) }

    GlassScreen(
        topBar = {
            Column {
                GlassTopBar(title = stringResource(R.string.nutricion_titulo))
                DisclaimerDeNutricion()
                Spacer(Modifier.height(GlassSpacing.s))
            }
        },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState) { data -> AvisoConAccion(data) }
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.NUTRICION,
                    onIrAHoy = onIrAHoy,
                    onIrAEntrenar = onIrAEntrenar,
                    onIrAProgreso = onIrAProgreso,
                    onIrAPerfil = onIrAPerfil,
                    onIrANutricion = {},
                )
            }
        },
        // Con comidas el contenido scrollea entero. Sin ellas, el mensaje ocupa el resto y scrollea él.
        scrollable = plan is EstadoDelPlan.ConComidas,
    ) {
        when (plan) {
            // Mientras Room no responde no se dibuja nada: ni spinner ni "0 de 2.100" (spec 3.6).
            EstadoDelPlan.Inicializando -> Unit
            EstadoDelPlan.Cargando -> CargandoConTexto(
                texto = stringResource(R.string.nutricion_cargando),
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            )
            EstadoDelPlan.SinPlan -> MensajeConAccion(
                titulo = stringResource(R.string.nutricion_sin_plan_titulo),
                cuerpo = stringResource(R.string.nutricion_sin_plan_cuerpo),
                accion = stringResource(R.string.nutricion_sin_plan_boton),
                revisando = state.revisando,
                onAccion = onReintentar,
                alFinal = {},
            )
            EstadoDelPlan.NuncaDescargadaSinConexion -> MensajeConAccion(
                titulo = stringResource(R.string.nutricion_sin_conexion_titulo),
                cuerpo = stringResource(R.string.nutricion_sin_conexion_cuerpo),
                accion = stringResource(R.string.nutricion_reintentar),
                revisando = state.revisando,
                onAccion = onReintentar,
                alFinal = {},
            )
            EstadoDelPlan.ErrorDeDescarga -> MensajeConAccion(
                titulo = stringResource(R.string.nutricion_error_titulo),
                cuerpo = stringResource(R.string.nutricion_error_cuerpo),
                accion = stringResource(R.string.nutricion_reintentar),
                revisando = state.revisando,
                onAccion = onReintentar,
                alFinal = {},
            )
            EstadoDelPlan.DiaSinComidas -> MensajeSinAccion(
                titulo = stringResource(R.string.nutricion_dia_sin_comidas_titulo),
                cuerpo = stringResource(R.string.nutricion_dia_sin_comidas_cuerpo),
            )
            is EstadoDelPlan.ConComidas -> DiaConComidas(
                dia = plan,
                comidasRechazadas = state.comidasRechazadas,
                onComiLoAsignado = onComiLoAsignado,
                onCambiar = onCambiar,
                onAbrirDetalle = { detalleDe = it },
            )
        }
    }

    val abierta = (plan as? EstadoDelPlan.ConComidas)?.comidas
        ?.firstOrNull { it.id == detalleDe }
        ?.takeIf { it.estado is EstadoDeComida.Registrada }
    if (abierta != null) {
        DetalleDeComida(comida = abierta, onCerrar = { detalleDe = null })
    }
}

/** Un `Snackbar` de M3 cuya acción mide al menos 48 dp. */
@Composable
internal fun AvisoConAccion(data: SnackbarData) {
    Snackbar(
        modifier = Modifier.padding(GlassSpacing.m),
        action = data.visuals.actionLabel?.let { texto ->
            @Composable {
                TextButton(onClick = { data.performAction() }) { Text(text = texto) }
            }
        },
    ) { Text(text = data.visuals.message) }
}

@Composable
private fun DiaConComidas(
    dia: EstadoDelPlan.ConComidas,
    comidasRechazadas: Int,
    onComiLoAsignado: (String) -> Unit,
    onCambiar: (String) -> Unit,
    onAbrirDetalle: (String) -> Unit,
) {
    val colors = GlasserTheme.colors
    if (comidasRechazadas > 0) {
        // Sin botones: no hay reintentar ni descartar (spec 0.8).
        GlassErrorBanner(
            message = pluralStringResource(R.plurals.nutricion_rechazadas, comidasRechazadas, comidasRechazadas),
        )
        Spacer(Modifier.height(GlassSpacing.s))
    }
    // Con fuente grande la comparativa ocupa casi toda la pantalla: lo que se puede hacer ahora va primero.
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val proxima = dia.comidas.firstOrNull { (it.estado as? EstadoDeComida.Pendiente)?.proxima == true }
    val tarjeta: @Composable (ComidaDelDia) -> Unit = { comida ->
        when (val estado = comida.estado) {
            is EstadoDeComida.Pendiente -> TarjetaPendiente(
                comida = comida,
                estado = estado,
                onComiLoAsignado = { onComiLoAsignado(comida.id) },
                onCambiar = { onCambiar(comida.id) },
            )
            is EstadoDeComida.Registrada -> TarjetaRegistrada(
                comida = comida,
                estado = estado,
                onClick = { onAbrirDetalle(comida.id) },
            )
        }
    }
    val adelante = if (fuenteGrande) proxima else null
    if (adelante != null) {
        tarjeta(adelante)
        Spacer(Modifier.height(GlassSpacing.m))
    }
    ComparativaDelDiaCard(fecha = dia.fecha, comparativa = dia.comparativa)
    Spacer(Modifier.height(GlassSpacing.m))
    if (dia.todasRegistradas) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
            Spacer(Modifier.width(GlassSpacing.s))
            Text(
                text = stringResource(R.string.nutricion_todas_registradas),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
    }
    Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
        dia.comidas.filter { it !== adelante }.forEach { comida -> tarjeta(comida) }
    }
    Spacer(Modifier.height(GlassSpacing.xxl))
}

// region Comparativa

/**
 * La comparativa del día (spec 3.4): kcal y los tres macros, asignados contra consumidos, con texto además de las
 * barras. Es un solo foco para TalkBack y las barras son decorativas. Con fuente grande cada macro apila la
 * etiqueta y el valor.
 */
@Composable
private fun ComparativaDelDiaCard(fecha: LocalDate, comparativa: ComparativaDelDia) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dia = fecha.dayOfWeek.getDisplayName(TextStyle.FULL, LOCALE_AR)
    val asignado = comparativa.asignado
    val consumido = comparativa.consumido
    val solo = comparativa.soloLibres
    val kcalAsignadas = redondear(asignado.kcalCentesimas)
    val kcalConsumidas = redondear(consumido.kcalCentesimas)
    val titular = if (solo) {
        stringResource(R.string.nutricion_comparativa_solo_libres)
    } else {
        resources.diferenciaDeKcal(kcalAsignadas - kcalConsumidas, kcalAsignadas)
    }
    val detalleDeKcal = if (solo) {
        stringResource(R.string.nutricion_comparativa_kcal_asignadas, conMiles(kcalAsignadas))
    } else {
        stringResource(R.string.nutricion_comparativa_kcal, conMiles(kcalConsumidas), conMiles(kcalAsignadas))
    }
    val macros = listOf(
        FilaDeMacro(R.string.nutricion_proteinas, asignado.proteinasCentesimas, consumido.proteinasCentesimas, colors.macroProtein),
        FilaDeMacro(R.string.nutricion_carbohidratos, asignado.carbohidratosCentesimas, consumido.carbohidratosCentesimas, colors.macroCarbs),
        FilaDeMacro(R.string.nutricion_grasas, asignado.grasasCentesimas, consumido.grasasCentesimas, colors.macroFat),
    )
    val descripcion = resources.getString(
        R.string.nutricion_comparativa_cd,
        dia,
        resources.kcalHabladas(titular, kcalConsumidas, kcalAsignadas, solo),
        resources.gramosHablados(asignado.proteinasCentesimas, consumido.proteinasCentesimas, solo),
        resources.gramosHablados(asignado.carbohidratosCentesimas, consumido.carbohidratosCentesimas, solo),
        resources.gramosHablados(asignado.grasasCentesimas, consumido.grasasCentesimas, solo),
    ) + libresHabladas(resources, comparativa.comidasLibres)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    ) {
        Text(
            text = stringResource(R.string.nutricion_comparativa_dia, dia),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(text = titular, style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        Text(text = detalleDeKcal, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        Spacer(Modifier.height(GlassSpacing.s))
        GlassProgressBar(progress = fraccion(consumido.kcalCentesimas, asignado.kcalCentesimas), stateDescription = null, height = 7.dp)
        macros.forEach { macro ->
            Spacer(Modifier.height(GlassSpacing.m))
            MacroDelDia(macro = macro, soloLibres = solo)
        }
        if (comparativa.comidasLibres > 0) {
            Spacer(Modifier.height(GlassSpacing.m))
            Text(
                text = pluralStringResource(
                    R.plurals.nutricion_comparativa_libres,
                    comparativa.comidasLibres,
                    comparativa.comidasLibres,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

private class FilaDeMacro(val etiqueta: Int, val asignado: Long, val consumido: Long, val color: Color)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroDelDia(macro: FilaDeMacro, soloLibres: Boolean) {
    val colors = GlasserTheme.colors
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(macro.etiqueta),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary,
        )
        Text(
            text = if (soloLibres) {
                stringResource(R.string.nutricion_comparativa_gramos_asignados, enteroConMiles(macro.asignado))
            } else {
                stringResource(
                    R.string.nutricion_comparativa_gramos,
                    enteroConMiles(macro.consumido),
                    enteroConMiles(macro.asignado),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
    Spacer(Modifier.height(GlassSpacing.xs))
    GlassProgressBar(
        progress = fraccion(macro.consumido, macro.asignado),
        stateDescription = null,
        height = 7.dp,
        color = macro.color,
    )
}

/** Cuánto de lo asignado se consumió, de 0 a 1: pasarse llena la barra y el texto dice cuánto. Sin asignado, vacía. */
private fun fraccion(consumido: Long, asignado: Long): Float =
    if (asignado <= 0) 0f else (consumido.toDouble() / asignado).toFloat().coerceIn(0f, 1f)

/** "Te faltan 860 kcal: 1.240 de 2.100 kilocalorías" para TalkBack; con solo comidas libres, lo asignado. */
private fun Resources.kcalHabladas(titular: String, consumidas: Long, asignadas: Long, soloLibres: Boolean): String =
    if (soloLibres) {
        getString(R.string.nutricion_comparativa_cd_kcal_asignadas, titular.trimEnd('.'), conMiles(asignadas))
    } else {
        getString(R.string.nutricion_comparativa_cd_kcal, titular, conMiles(consumidas), conMiles(asignadas))
    }

private fun Resources.gramosHablados(asignado: Long, consumido: Long, soloLibres: Boolean): String =
    if (soloLibres) {
        getString(R.string.nutricion_comparativa_cd_gramos_asignados, enteroConMiles(asignado))
    } else {
        getString(R.string.nutricion_comparativa_cd_gramos, enteroConMiles(consumido), enteroConMiles(asignado))
    }

private fun libresHabladas(resources: Resources, libres: Int): String =
    if (libres > 0) " " + resources.getQuantityString(R.plurals.nutricion_comparativa_libres, libres, libres) else ""

// endregion

// region Tarjetas de comida

/** La próxima pendiente es `Active` con el botón grande; las demás son `Pending` con el botón compacto (spec 3.4). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaPendiente(
    comida: ComidaDelDia,
    estado: EstadoDeComida.Pendiente,
    onComiLoAsignado: () -> Unit,
    onCambiar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val descripcion = resources.getString(
        R.string.nutricion_pendiente_cd,
        comida.nombre,
        resources.macrosHablados(comida.asignado),
        comida.alimentos.joinToString(". ") { resources.alimentoEnLinea(it, hablado = true) },
    )
    val comiCd = stringResource(R.string.nutricion_comi_lo_asignado_cd, comida.nombre)
    val cambiarCd = stringResource(R.string.nutricion_cambiar_cd, comida.nombre)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
        variant = if (estado.proxima) GlassCardVariant.Active else GlassCardVariant.Pending,
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = comida.nombre,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(GlassSpacing.s))
            GlassStatusChip(text = stringResource(R.string.nutricion_chip_pendiente))
        }
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = resources.macrosEnLinea(comida.asignado),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
            comida.alimentos.forEach { alimento ->
                Text(
                    text = resources.alimentoEnLinea(alimento),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.m))
        if (estado.proxima) {
            GlassPrimaryButton(
                text = stringResource(R.string.nutricion_comi_lo_asignado),
                onClick = onComiLoAsignado,
                enabled = !estado.registrando,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = comiCd },
            )
            GlassTextButton(
                text = stringResource(R.string.nutricion_cambiar),
                onClick = onCambiar,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.semantics { contentDescription = cambiarCd },
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCompactButton(
                    text = stringResource(R.string.nutricion_comi_lo_asignado),
                    onClick = onComiLoAsignado,
                    enabled = !estado.registrando,
                    modifier = Modifier.semantics { contentDescription = comiCd },
                )
                GlassTextButton(
                    text = stringResource(R.string.nutricion_cambiar),
                    onClick = onCambiar,
                    tone = GlassTextButtonTone.Accent,
                    modifier = Modifier.semantics { contentDescription = cambiarCd },
                )
            }
        }
    }
}

/**
 * Una comida registrada, compacta en una fila (spec 3.4). La libre dice "Sin macros" y nunca un 0. El estado del
 * envío es texto al final de la línea, y el rechazo suma `ic_alert`: el color no es el único portador.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaRegistrada(comida: ComidaDelDia, estado: EstadoDeComida.Registrada, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val marca = when (estado.marca) {
        MarcaDeEnvio.NINGUNA -> ""
        MarcaDeEnvio.SIN_ENVIAR -> stringResource(R.string.nutricion_marca_sin_enviar)
        MarcaDeEnvio.NO_SE_PUDO_ENVIAR -> stringResource(R.string.nutricion_marca_no_se_pudo_enviar)
    }
    val marcaHablada = when (estado.marca) {
        MarcaDeEnvio.NINGUNA -> ""
        MarcaDeEnvio.SIN_ENVIAR -> ", " + stringResource(R.string.nutricion_marca_sin_enviar_hablado)
        MarcaDeEnvio.NO_SE_PUDO_ENVIAR -> ", " + stringResource(R.string.nutricion_marca_no_se_pudo_enviar_hablado)
    }
    val consumido = estado.registro.consumido
    val resumen = if (consumido == null) {
        stringResource(R.string.nutricion_sin_macros)
    } else {
        stringResource(R.string.nutricion_kcal, enteroConMiles(consumido.kcalCentesimas))
    }
    val descripcion = if (consumido == null) {
        resources.getString(R.string.nutricion_registrada_libre_cd, comida.nombre, marcaHablada)
    } else {
        resources.getString(
            R.string.nutricion_registrada_cd,
            comida.nombre,
            resources.getString(R.string.nutricion_kcal_hablado, enteroConMiles(consumido.kcalCentesimas)),
            marcaHablada,
        )
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
        variant = GlassCardVariant.Completed,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = comida.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (estado.libre) {
                        GlassStatusChip(text = stringResource(R.string.nutricion_chip_libre))
                    } else {
                        GlassStatusChip(
                            text = stringResource(R.string.nutricion_chip_registrada),
                            tone = GlassStatusTone.Positive,
                            icon = R.drawable.ic_check,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (estado.marca == MarcaDeEnvio.NO_SE_PUDO_ENVIAR) {
                            GlassIcon(icon = R.drawable.ic_alert, tint = colors.textPrimary, size = 16.dp)
                            Spacer(Modifier.width(GlassSpacing.xs))
                        }
                        Text(
                            text = resumen + marca,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
            Spacer(Modifier.width(GlassSpacing.s))
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
    }
}

// endregion

/**
 * El detalle de solo lectura de una comida registrada (spec 3.6): cómo se registró y cuánto sumó. De una libre,
 * lo que escribió el alumno y "Sin macros".
 */
@Composable
private fun DetalleDeComida(comida: ComidaDelDia, onCerrar: () -> Unit) {
    val estado = comida.estado as EstadoDeComida.Registrada
    val registro = estado.registro
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val modo = when (registro.modalidad) {
        ModalidadDeComida.PLAN_COMPLETO -> R.string.nutricion_detalle_modo_plan_completo
        ModalidadDeComida.EDITADO -> R.string.nutricion_detalle_modo_editado
        ModalidadDeComida.REEMPLAZADO -> R.string.nutricion_detalle_modo_reemplazado
        ModalidadDeComida.LIBRE -> R.string.nutricion_detalle_modo_libre
    }
    GlassDialog(
        onDismiss = onCerrar,
        titulo = comida.nombre,
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                Text(text = stringResource(modo), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                registro.descripcion?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
                // Del plan completo, lo asignado; de un EDITADO o un REEMPLAZADO, lo que se registró (spec 3.6).
                // Si no se conocen los macros de un alimento se dice "Sin macros": nunca un 0 (regla 5).
                val lineas = if (registro.modalidad == ModalidadDeComida.PLAN_COMPLETO) {
                    comida.alimentos.map { it to it.macros }
                } else {
                    registro.alimentos.map { it.comoPlanificado() to it.macros }
                }
                lineas.forEach { (alimento, macros) ->
                    val aporte = macros?.let { resources.getString(R.string.nutricion_kcal, enteroConMiles(it.kcalCentesimas)) }
                        ?: resources.getString(R.string.nutricion_sin_macros)
                    Text(
                        text = resources.alimentoEnLinea(alimento) + " · " + aporte,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.nutricion_detalle_total, registro.consumido.enTexto(resources)),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
        },
        acciones = {
            GlassTextButton(
                text = stringResource(R.string.nutricion_detalle_cerrar),
                onClick = onCerrar,
                tone = GlassTextButtonTone.Accent,
            )
        },
    )
}

/** El total de un registro: los macros en una línea o, si es libre (`null`), "Sin macros". Nunca un 0. */
private fun Macros?.enTexto(resources: Resources): String =
    if (this == null) resources.getString(R.string.nutricion_sin_macros) else resources.macrosEnLinea(this)

// region Previews

private fun comidaDePrueba(id: String, nombre: String, estado: EstadoDeComida) = ComidaDelDia(
    id = id,
    nombre = nombre,
    asignado = Macros(64_000, 4_800, 7_000, 1_800),
    alimentos = listOf(alimentoDeEjemplo("Pechuga de pollo", 15_000), alimentoDeEjemplo("Arroz integral", 12_000)),
    estado = estado,
)

private fun alimentoDeEjemplo(nombre: String, gramos: Long) =
    AlimentoPlanificado(
        id = nombre, alimentoId = nombre, nombre = nombre, marca = null, porcionId = "p", porcionDescripcion = "100 g",
        porcionGramosCentesimas = 10_000, cantidadCentesimas = gramos / 100, macros = Macros(16_500, 3_100, 0, 360),
        macrosPorcion = Macros(16_500, 3_100, 0, 360),
    )

@Preview(name = "Nutrición — con comidas", widthDp = 360, heightDp = 780)
@Composable
private fun NutricionConComidasPreview() {
    GlasserTheme {
        NutricionContent(
            state = NutricionUiState(
                plan = EstadoDelPlan.ConComidas(
                    fecha = LocalDate.of(2026, 10, 29),
                    comparativa = ComparativaDelDia(Macros(210_000, 15_000, 23_000, 7_000), Macros(124_000, 8_200, 14_000, 3_100), 1, 0),
                    comidas = listOf(
                        comidaDePrueba("c-1", "Almuerzo", EstadoDeComida.Pendiente(proxima = true, registrando = false)),
                        comidaDePrueba("c-2", "Merienda", EstadoDeComida.Pendiente(proxima = false, registrando = false)),
                    ),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrAProgreso = {},
            onIrAPerfil = {},
            onComiLoAsignado = {},
            onCambiar = {},
            onReintentar = {},
        )
    }
}

@Preview(name = "Nutrición — sin plan, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun NutricionSinPlanFuenteGrandePreview() {
    GlasserTheme {
        NutricionContent(
            state = NutricionUiState(plan = EstadoDelPlan.SinPlan),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrAProgreso = {},
            onIrAPerfil = {},
            onComiLoAsignado = {},
            onCambiar = {},
            onReintentar = {},
        )
    }
}

// endregion
