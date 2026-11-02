package com.glasser.android.feature.nutricion.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.MensajeConAccion
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

/** Escala de fuente hasta la que crece el número de un campo: más grande no entra en el ancho de la tarjeta. */
private const val TOPE_DE_ESCALA_NUMERICA = 1.3f

/** Espera antes de que TalkBack lea el total de la comida, para no leer cada paso de un stepper mantenido (spec 4.9). */
private const val ANTIRREBOTE_DEL_TOTAL_MS = 1_000L

/**
 * Pantalla Registrar comida (docs/diseno/nutricion.md 4). [onGuardada] recibe el registro y el nombre de la comida
 * y vuelve a Nutrición, que ofrece "Deshacer"; [onCerrar] vuelve sin guardar. Con cambios sin guardar, atrás y la
 * flecha preguntan antes de descartar.
 */
@Composable
fun RegistrarComidaScreen(
    onCerrar: () -> Unit,
    onGuardada: (registroId: String, nombre: String) -> Unit,
    onCambiarAlimento: (clave: String) -> Unit,
    onAgregarAlimento: () -> Unit,
    viewModel: RegistrarComidaViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val alGuardar by rememberUpdatedState(onGuardada)
    val hayCambios = (state as? RegistrarComidaUiState.Contenido)?.hayCambios == true
    val alAtras = { if (hayCambios) viewModel.onPedirSalida() else onCerrar() }

    BackHandler(enabled = hayCambios, onBack = alAtras)
    LaunchedEffect(viewModel) {
        viewModel.guardada.collect { guardada ->
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            alGuardar(guardada.registroId, guardada.nombre)
        }
    }

    RegistrarComidaContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onAtras = alAtras,
        onDescartar = onCerrar,
        onModoChange = viewModel::onModoChange,
        onCantidadChange = viewModel::onCantidadChange,
        onCantidadPaso = viewModel::onCantidadPaso,
        onQuitar = viewModel::onQuitar,
        onCambiar = onCambiarAlimento,
        onAgregar = onAgregarAlimento,
        onAvisoMostrado = viewModel::onAvisoMostrado,
        onDeshacerQuitar = viewModel::onDeshacerQuitar,
        onQuitadoDescartado = viewModel::onQuitadoDescartado,
        onVolverALoAsignado = viewModel::onVolverALoAsignado,
        onTextoLibreChange = viewModel::onTextoLibreChange,
        onSeguirEditando = viewModel::onSeguirEditando,
        onGuardar = viewModel::onGuardar,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistrarComidaContent(
    state: RegistrarComidaUiState,
    snackbarHostState: SnackbarHostState,
    onAtras: () -> Unit,
    onDescartar: () -> Unit,
    onModoChange: (libre: Boolean) -> Unit,
    onCantidadChange: (clave: String, texto: String) -> Unit,
    onCantidadPaso: (clave: String, valor: Double) -> Unit,
    onQuitar: (clave: String) -> Unit,
    onCambiar: (clave: String) -> Unit,
    onAgregar: () -> Unit,
    onAvisoMostrado: () -> Unit,
    onDeshacerQuitar: () -> Unit,
    onQuitadoDescartado: (clave: String) -> Unit,
    onVolverALoAsignado: () -> Unit,
    onTextoLibreChange: (String) -> Unit,
    onSeguirEditando: () -> Unit,
    onGuardar: () -> Unit,
) {
    val contenido = state as? RegistrarComidaUiState.Contenido

    GlassScreen(
        topBar = {
            Column {
                GlassTopBar(
                    title = contenido?.comidaNombre ?: stringResource(R.string.nutricion_titulo),
                    navigation = {
                        GlassIconButton(
                            icon = R.drawable.ic_arrow_left,
                            contentDescription = stringResource(R.string.nutricion_registrar_volver_cd),
                            onClick = if (contenido != null) onAtras else onDescartar,
                        )
                    },
                )
                // Fijo debajo de la barra, como en Nutrición: no scrollea y no se pierde de vista (RNF-28, spec 0.7).
                if (contenido != null) DisclaimerDeNutricion()
            }
        },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState) { data -> AvisoConAccion(data) }
                if (contenido != null) PieDeGuardar(contenido, onGuardar)
            }
        },
        scrollable = contenido != null,
    ) {
        when (state) {
            // Todo viene de Room: es instantáneo y no hay nada que dibujar mientras tanto.
            RegistrarComidaUiState.Cargando -> Unit
            RegistrarComidaUiState.NoDisponible -> MensajeConAccion(
                titulo = stringResource(R.string.nutricion_registrar_no_disponible_titulo),
                cuerpo = stringResource(R.string.nutricion_registrar_no_disponible_cuerpo),
                accion = stringResource(R.string.nutricion_registrar_no_disponible_boton),
                revisando = false,
                onAccion = onDescartar,
                alFinal = {},
            )
            is RegistrarComidaUiState.Contenido -> Formulario(
                contenido = state,
                onModoChange = onModoChange,
                onCantidadChange = onCantidadChange,
                onCantidadPaso = onCantidadPaso,
                onQuitar = onQuitar,
                onCambiar = onCambiar,
                onAgregar = onAgregar,
                onVolverALoAsignado = onVolverALoAsignado,
                onTextoLibreChange = onTextoLibreChange,
            )
        }
    }

    if (contenido != null) {
        AvisoDeAlimentoQuitado(
            quitado = contenido.quitado,
            snackbarHostState = snackbarHostState,
            onDeshacer = onDeshacerQuitar,
            onDescartado = onQuitadoDescartado,
        )
        AvisoDeAlimentoElegido(aviso = contenido.aviso, snackbarHostState = snackbarHostState, onMostrado = onAvisoMostrado)
        if (contenido.confirmandoSalida) {
            DialogoDeDescartar(onSeguirEditando = onSeguirEditando, onDescartar = onDescartar)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Formulario(
    contenido: RegistrarComidaUiState.Contenido,
    onModoChange: (Boolean) -> Unit,
    onCantidadChange: (String, String) -> Unit,
    onCantidadPaso: (String, Double) -> Unit,
    onQuitar: (String) -> Unit,
    onCambiar: (String) -> Unit,
    onAgregar: () -> Unit,
    onVolverALoAsignado: () -> Unit,
    onTextoLibreChange: (String) -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()

    Spacer(Modifier.height(GlassSpacing.s))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        modifier = Modifier.semantics { contentDescription = resources.getString(R.string.nutricion_registrar_tipo) },
    ) {
        GlassSelectionChip(
            text = stringResource(R.string.nutricion_registrar_con_alimentos),
            selected = !contenido.libre,
            onClick = { onModoChange(false) },
        )
        GlassSelectionChip(
            text = stringResource(R.string.nutricion_registrar_libre),
            selected = contenido.libre,
            onClick = { onModoChange(true) },
        )
    }
    if (contenido.errorAlGuardar) {
        Spacer(Modifier.height(GlassSpacing.m))
        GlassErrorBanner(message = stringResource(R.string.nutricion_registrar_error_guardar))
    }
    Spacer(Modifier.height(GlassSpacing.m))

    if (contenido.libre) {
        ComidaLibre(texto = contenido.textoLibre, onTextoChange = onTextoLibreChange)
    } else {
        Text(
            text = stringResource(R.string.nutricion_registrar_asignado, resources.macrosEnLinea(contenido.asignado)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            contenido.alimentos.forEach { alimento ->
                TarjetaDeAlimento(
                    alimento = alimento,
                    onCantidadChange = { onCantidadChange(alimento.clave, it) },
                    onCantidadPaso = { onCantidadPaso(alimento.clave, it) },
                    onCambiar = { onCambiar(alimento.clave) },
                    onQuitar = { onQuitar(alimento.clave) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.s))
        GlassTextButton(
            text = stringResource(R.string.nutricion_registrar_agregar),
            onClick = onAgregar,
            tone = GlassTextButtonTone.Accent,
            icon = R.drawable.ic_plus,
        )
        if (contenido.cambiosEnAlimentos) {
            Spacer(Modifier.height(GlassSpacing.m))
            GlassTextButton(
                text = stringResource(R.string.nutricion_registrar_volver_a_lo_asignado),
                onClick = onVolverALoAsignado,
            )
        }
    }
    Spacer(Modifier.height(GlassSpacing.l))
    Spacer(Modifier.height(GlassSpacing.xxl))
}

/** Un alimento de la comida: su cantidad por teclado o con el stepper, "Cambiar" y "Quitar" (spec 4.4 y 4.7). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaDeAlimento(
    alimento: AlimentoEnEdicion,
    onCantidadChange: (String) -> Unit,
    onCantidadPaso: (Double) -> Unit,
    onCambiar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val gramos = alimento.unidad == UnidadDeCantidad.GRAMOS
    val paso = formatearCentesimas(((if (gramos) PASO_EN_GRAMOS else PASO_EN_PORCIONES) * 100).roundToLong())
    val enGramos = stringResource(R.string.nutricion_registrar_unidad_gramos)
    val enPorciones = stringResource(R.string.nutricion_registrar_unidad_porciones)
    val valor = alimento.valorDelStepper
    val valorTexto = formatearCentesimas((valor * 100).roundToLong())
    val valorHablado = if (gramos) {
        stringResource(R.string.nutricion_cantidad_gramos_hablado, valorTexto)
    } else {
        pluralPorciones(valorTexto, valor == 1.0)
    }
    val quitarCd = stringResource(R.string.nutricion_registrar_quitar_cd, alimento.base.nombre)
    val cambiarCd = stringResource(R.string.nutricion_registrar_cambiar_cd, alimento.base.nombre)

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = alimento.base.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        alimento.base.macrosPorcion?.let { porcion ->
            Text(
                text = stringResource(
                    R.string.nutricion_registrar_por_porcion,
                    enteroConMiles(porcion.kcalCentesimas),
                    alimento.base.porcionDescripcion,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        GlassNumericField(
            value = alimento.cantidadTexto,
            onValueChange = onCantidadChange,
            label = stringResource(R.string.nutricion_registrar_cantidad),
            modifier = Modifier.fillMaxWidth(),
            unit = if (gramos) enGramos else enPorciones,
            keyboardType = KeyboardType.Decimal,
            enabled = alimento.editable,
            errorMessage = if (alimento.cantidadConError) stringResource(R.string.nutricion_registrar_cantidad_error) else null,
            placeholder = null,
            accessibilityLabel = stringResource(
                if (gramos) R.string.nutricion_registrar_cantidad_cd_gramos else R.string.nutricion_registrar_cantidad_cd_porciones,
                alimento.base.nombre,
            ),
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        GlassStepper(
            value = valor,
            onValueChange = onCantidadPaso,
            valueText = valorTexto,
            valueDescription = valorHablado,
            decreaseLabel = stringResource(
                if (gramos) R.string.nutricion_registrar_menos_gramos else R.string.nutricion_registrar_menos_porciones,
                paso,
            ),
            increaseLabel = stringResource(
                if (gramos) R.string.nutricion_registrar_mas_gramos else R.string.nutricion_registrar_mas_porciones,
                paso,
            ),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            step = if (gramos) PASO_EN_GRAMOS else PASO_EN_PORCIONES,
            min = 0.0,
            max = alimento.maximoDelStepper,
            unit = null,
            enabled = alimento.editable,
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s), verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs)) {
            GlassTextButton(
                text = stringResource(R.string.nutricion_registrar_cambiar),
                onClick = onCambiar,
                modifier = Modifier.semantics { contentDescription = cambiarCd },
            )
            GlassTextButton(
                text = stringResource(R.string.nutricion_registrar_quitar),
                onClick = onQuitar,
                icon = R.drawable.ic_trash,
                modifier = Modifier.semantics { contentDescription = quitarCd },
            )
        }
    }
}

@Composable
private fun pluralPorciones(texto: String, una: Boolean): String =
    pluralStringResource(R.plurals.nutricion_cantidad_porciones, if (una) 1 else 2, texto)

/** El modo "Libre": un texto de hasta 200 caracteres, con contador. La comida queda registrada y no suma macros. */
@Composable
private fun ComidaLibre(texto: String, onTextoChange: (String) -> Unit) {
    val colors = GlasserTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        GlassTextField(
            value = texto,
            onValueChange = onTextoChange,
            label = stringResource(R.string.nutricion_registrar_libre_etiqueta),
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            imeAction = ImeAction.Done,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.nutricion_registrar_libre_contador, texto.length, LARGO_MAXIMO_DE_LA_COMIDA_LIBRE),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(GlassSpacing.m))
    Row(verticalAlignment = Alignment.Top) {
        GlassIcon(
            icon = R.drawable.ic_info,
            tint = colors.textSecondary,
            size = 16.dp,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.width(GlassSpacing.s))
        Text(
            text = stringResource(R.string.nutricion_registrar_libre_aviso),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

/**
 * El pie fijo (spec 4.4): los macros de esta comida, la ayuda de por qué no se puede guardar, si corresponde, y
 * "Guardar comida" de 56 dp a ancho completo. En modo Libre no hay macros.
 */
@Composable
private fun PieDeGuardar(contenido: RegistrarComidaUiState.Contenido, onGuardar: () -> Unit) {
    val colors = GlasserTheme.colors
    val ayuda = when {
        contenido.sinAlimentos -> R.string.nutricion_registrar_ayuda_sin_alimentos
        contenido.hayCantidadInvalida -> R.string.nutricion_registrar_ayuda_cantidad
        contenido.libreVacia -> R.string.nutricion_registrar_ayuda_libre
        else -> null
    }?.let { stringResource(it) }
    val total = contenido.total.takeIf { !contenido.libre }

    PieDeAccionPrimaria {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (total != null && contenido.alimentos.isNotEmpty()) {
                TotalDeLaComida(total)
                Spacer(Modifier.height(GlassSpacing.s))
            }
            if (ayuda != null) {
                Text(text = ayuda, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(GlassSpacing.s))
            }
            GlassPrimaryButton(
                text = stringResource(R.string.nutricion_registrar_guardar),
                onClick = onGuardar,
                enabled = contenido.puedeGuardar,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { if (ayuda != null) stateDescription = ayuda },
            )
        }
    }
}

/**
 * "Esta comida: 590 kcal · P 44 · C 66 · G 15". Se actualiza al instante en pantalla; para TalkBack es una región
 * `Polite` cuya lectura espera [ANTIRREBOTE_DEL_TOTAL_MS], así un stepper mantenido no lee cada paso.
 */
@Composable
private fun TotalDeLaComida(total: Macros) {
    val resources = rememberResources()
    val texto = resources.getString(R.string.nutricion_registrar_total, resources.macrosEnLinea(total))
    val hablado = resources.getString(R.string.nutricion_registrar_total_cd, resources.macrosHablados(total))
    var anunciado by remember { mutableStateOf(hablado) }
    LaunchedEffect(hablado) {
        delay(ANTIRREBOTE_DEL_TOTAL_MS)
        anunciado = hablado
    }
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = anunciado
        },
    )
}

/**
 * El `Snackbar` "Quitaste {A}" con "Deshacer" (spec 4.7). Quitar otro alimento reemplaza al aviso; si se cierra
 * solo, ese alimento ya no se ofrece.
 */
@Composable
private fun AvisoDeAlimentoQuitado(
    quitado: AlimentoQuitado?,
    snackbarHostState: SnackbarHostState,
    onDeshacer: () -> Unit,
    onDescartado: (clave: String) -> Unit,
) {
    val nombre = quitado?.alimento?.base?.nombre
    val mensaje = nombre?.let { stringResource(R.string.nutricion_registrar_quitaste, it) }
    val accion = stringResource(R.string.nutricion_deshacer)
    val alDeshacer by rememberUpdatedState(onDeshacer)
    val alDescartar by rememberUpdatedState(onDescartado)

    LaunchedEffect(quitado?.alimento?.clave) {
        val clave = quitado?.alimento?.clave ?: return@LaunchedEffect
        val resultado = snackbarHostState.showSnackbar(
            message = checkNotNull(mensaje),
            actionLabel = accion,
            duration = SnackbarDuration.Long,
        )
        when (resultado) {
            SnackbarResult.ActionPerformed -> alDeshacer()
            SnackbarResult.Dismissed -> alDescartar(clave)
        }
    }
}

/** El `Snackbar` que sigue a elegir un alimento (spec 4.7, 6.6 y 7.6). Se muestra una sola vez: al cerrarse, el estado lo olvida. */
@Composable
private fun AvisoDeAlimentoElegido(aviso: AvisoDeAlimento?, snackbarHostState: SnackbarHostState, onMostrado: () -> Unit) {
    val mensaje = when (aviso) {
        null -> null
        is AvisoDeAlimento.Cambiado -> stringResource(R.string.nutricion_registrar_cambiaste, aviso.anterior, aviso.nuevo)
        is AvisoDeAlimento.Agregado -> stringResource(R.string.nutricion_registrar_agregamos, aviso.nombre)
        is AvisoDeAlimento.GuardadoYAgregado -> stringResource(R.string.nutricion_registrar_guardamos_y_agregamos, aviso.nombre)
        is AvisoDeAlimento.YaEstaba -> stringResource(R.string.nutricion_registrar_ya_estaba, aviso.nombre)
    }
    val alMostrar by rememberUpdatedState(onMostrado)
    LaunchedEffect(aviso) {
        if (mensaje == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(message = mensaje, duration = SnackbarDuration.Short)
        alMostrar()
    }
}

/** "¿Descartar los cambios?": "Seguir editando" es la salida segura y recibe el foco inicial (spec 4.7). */
@Composable
private fun DialogoDeDescartar(onSeguirEditando: () -> Unit, onDescartar: () -> Unit) {
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onSeguirEditando,
        titulo = stringResource(R.string.nutricion_registrar_descartar_titulo),
        contenido = {
            Text(
                text = stringResource(R.string.nutricion_registrar_descartar_cuerpo),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.nutricion_registrar_seguir_editando),
                onClick = onSeguirEditando,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.nutricion_registrar_descartar),
                onClick = onDescartar,
            )
        },
    )
}

private fun alimentoDeEjemplo(id: String, nombre: String, cantidad: Long) = AlimentoPlanificado(
    id = id, alimentoId = id, nombre = nombre, marca = null, porcionId = "p-$id", porcionDescripcion = "100 g",
    porcionGramosCentesimas = 10_000, cantidadCentesimas = cantidad, macros = Macros(16_500, 3_100, 0, 360),
    macrosPorcion = Macros(16_500, 3_100, 0, 360),
)

private fun contenidoDeEjemplo(libre: Boolean = false): RegistrarComidaUiState.Contenido {
    val planificados = listOf(alimentoDeEjemplo("a-1", "Pechuga de pollo", 150), alimentoDeEjemplo("a-2", "Arroz integral", 120))
    return RegistrarComidaUiState.Contenido(
        comidaId = "c-1",
        comidaNombre = "Almuerzo",
        asignado = Macros(64_000, 4_800, 7_000, 1_800),
        planificados = planificados,
        alimentos = planificados.map(AlimentoEnEdicion::de),
        libre = libre,
    )
}

@Composable
private fun PreviewDeRegistrar(contenido: RegistrarComidaUiState.Contenido) {
    GlasserTheme {
        RegistrarComidaContent(
            state = contenido,
            snackbarHostState = remember { SnackbarHostState() },
            onAtras = {},
            onDescartar = {},
            onModoChange = {},
            onCantidadChange = { _, _ -> },
            onCantidadPaso = { _, _ -> },
            onQuitar = {},
            onCambiar = {},
            onAgregar = {},
            onAvisoMostrado = {},
            onDeshacerQuitar = {},
            onQuitadoDescartado = {},
            onVolverALoAsignado = {},
            onTextoLibreChange = {},
            onSeguirEditando = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar comida — con alimentos", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarComidaPreview() = PreviewDeRegistrar(contenidoDeEjemplo())

@Preview(name = "Registrar comida — libre", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarComidaLibrePreview() = PreviewDeRegistrar(contenidoDeEjemplo(libre = true))

@Preview(name = "Registrar comida — fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun RegistrarComidaFuenteGrandePreview() = PreviewDeRegistrar(contenidoDeEjemplo())
