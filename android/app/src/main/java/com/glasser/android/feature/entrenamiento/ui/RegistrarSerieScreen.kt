package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.ObjetivoDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlin.math.roundToInt

/** Paso del stepper de peso: 2,5 kg. */
private const val PASO_DEL_PESO_KG = 2.5

/** Tope de la escala de fuente de los números de los campos y steppers: "999,99" tiene que entrar a 320 dp. */
private const val TOPE_DE_ESCALA_NUMERICA = 1.3f

/**
 * Pantalla Registrar serie del alumno (spec §6): peso, repeticiones y RIR precargados, y "Guardar serie" al
 * pie, sobre el teclado. [onGuardada] recibe el id de la serie guardada y si abrió un descanso (hay que ir al
 * Cronómetro) y cierra la pantalla; [onCerrar] vuelve sin guardar; [onVolverAHoy] es la salida del estado de error.
 */
@Composable
fun RegistrarSerieScreen(
    onCerrar: () -> Unit,
    onGuardada: (serieId: String, conDescanso: Boolean) -> Unit,
    onVolverAHoy: () -> Unit,
    viewModel: RegistrarSerieViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val alGuardar by rememberUpdatedState(onGuardada)

    MantenerPantallaEncendida()
    LaunchedEffect(viewModel) {
        viewModel.serieGuardada.collect { guardada ->
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            alGuardar(guardada.serieId, guardada.conDescanso)
        }
    }

    RegistrarSerieContent(
        state = state,
        onCerrar = onCerrar,
        onVolverAHoy = onVolverAHoy,
        onPesoChange = viewModel::onPesoChange,
        onPesoPaso = viewModel::onPesoPaso,
        onRepeticionesChange = viewModel::onRepeticionesChange,
        onRepeticionesPaso = viewModel::onRepeticionesPaso,
        onRirChange = viewModel::onRirChange,
        onGuardar = viewModel::onGuardar,
    )
}

@Composable
fun RegistrarSerieContent(
    state: RegistrarSerieUiState,
    onCerrar: () -> Unit,
    onVolverAHoy: () -> Unit,
    onPesoChange: (String) -> Unit,
    onPesoPaso: (centesimasKg: Int) -> Unit,
    onRepeticionesChange: (String) -> Unit,
    onRepeticionesPaso: (repeticiones: Int) -> Unit,
    onRirChange: (Int) -> Unit,
    onGuardar: () -> Unit,
) {
    val contenido = state as? RegistrarSerieUiState.Contenido

    GlassScreen(
        gradient = GlassGradient.Training,
        topBar = {
            GlassTopBar(
                title = contenido?.ejercicioNombre ?: stringResource(R.string.entrenamiento_sesion_titulo_generico),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.entrenamiento_registrar_cerrar_cd),
                        onClick = onCerrar,
                    )
                },
            )
        },
        bottomBar = {
            if (contenido != null) PieDeAccionPrimaria { BotonGuardar(contenido, onGuardar) }
        },
    ) {
        when (state) {
            // Todo viene de Room: es instantáneo y no hay nada que dibujar mientras tanto.
            RegistrarSerieUiState.Cargando -> Unit
            RegistrarSerieUiState.NoDisponible -> ErrorAlAbrirEntrenamiento(onVolverAHoy)
            is RegistrarSerieUiState.Contenido -> Formulario(
                contenido = state,
                onPesoChange = onPesoChange,
                onPesoPaso = onPesoPaso,
                onRepeticionesChange = onRepeticionesChange,
                onRepeticionesPaso = onRepeticionesPaso,
                onRirChange = onRirChange,
            )
        }
    }
}

/** "Guardar serie": 56 dp, a ancho completo, fijo sobre el teclado. Deshabilitado, su estado dice por qué. */
@Composable
private fun BotonGuardar(contenido: RegistrarSerieUiState.Contenido, onGuardar: () -> Unit) {
    val descripcion = stringResource(
        R.string.entrenamiento_registrar_guardar_cd,
        contenido.numeroDeSerie,
        contenido.ejercicioNombre,
    )
    val motivo = when {
        contenido.guardando -> null
        contenido.pesoVacio -> stringResource(R.string.entrenamiento_registrar_peso_ayuda)
        contenido.pesoConError -> stringResource(R.string.entrenamiento_registrar_peso_error)
        contenido.repeticionesConError -> stringResource(R.string.entrenamiento_registrar_repeticiones_error)
        contenido.faltanRepeticiones -> stringResource(R.string.entrenamiento_registrar_ayuda_repeticiones)
        else -> null
    }
    GlassPrimaryButton(
        text = stringResource(R.string.entrenamiento_registrar_guardar),
        onClick = onGuardar,
        enabled = contenido.puedeGuardar,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = descripcion
                if (motivo != null) stateDescription = motivo
            },
    )
}

@Composable
private fun Formulario(
    contenido: RegistrarSerieUiState.Contenido,
    onPesoChange: (String) -> Unit,
    onPesoPaso: (centesimasKg: Int) -> Unit,
    onRepeticionesChange: (String) -> Unit,
    onRepeticionesPaso: (repeticiones: Int) -> Unit,
    onRirChange: (Int) -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val focoPeso = remember { FocusRequester() }
    val focoRepeticiones = remember { FocusRequester() }
    // Sin un peso previo el campo de peso abre con el foco y el teclado numérico: hay que cargarlo.
    LaunchedEffect(Unit) { if (contenido.enfocarPeso) focoPeso.requestFocus() }

    val pesoValido = (contenido.peso as? PesoTipeado.Valido)?.centesimasKg
    val repeticiones = contenido.repeticiones

    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE

    Spacer(Modifier.height(GlassSpacing.s))
    if (fuenteGrande) {
        // La barra superior corta el nombre en dos renglones: con fuente grande se repite completo acá. Para
        // TalkBack es la misma información que el título, así que la copia no se lee.
        Text(
            text = contenido.ejercicioNombre,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.semantics { invisibleToUser() },
        )
    }
    val objetivo = contenido.objetivo
    Text(
        text = if (objetivo == null || contenido.esSerieExtra) {
            stringResource(R.string.entrenamiento_registrar_serie_extra, contenido.numeroDeSerie)
        } else {
            stringResource(
                R.string.entrenamiento_registrar_serie_titulo,
                contenido.numeroDeSerie,
                objetivo.series,
            )
        },
        style = MaterialTheme.typography.headlineSmall,
        color = colors.textPrimary,
    )
    if (objetivo != null) {
        Text(
            text = pluralStringResource(
                R.plurals.entrenamiento_registrar_objetivo,
                objetivo.repeticionesMax,
                resources.repeticionesCorto(objetivo.repeticionesMin, objetivo.repeticionesMax),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
    contenido.reemplazaA?.let { original ->
        Text(
            text = stringResource(R.string.entrenamiento_sesion_reemplaza_a, original),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
    if (contenido.esEjercicioExtra) {
        Text(
            text = stringResource(R.string.entrenamiento_registrar_extra_aviso),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
    Text(
        text = contenido.ultimaVez?.let {
            stringResource(R.string.entrenamiento_ultima_vez, formatearPeso(it.pesoCentesimasKg), it.repeticiones)
        } ?: stringResource(R.string.entrenamiento_ultima_vez_ninguna),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
    )
    contenido.nota?.let { nota ->
        Text(
            text = stringResource(R.string.entrenamiento_nota, nota),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
    Spacer(Modifier.height(GlassSpacing.l))
    if (contenido.errorAlGuardar) {
        GlassErrorBanner(message = stringResource(R.string.entrenamiento_registrar_error_guardar))
        Spacer(Modifier.height(GlassSpacing.m))
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        GlassNumericField(
            value = contenido.pesoTexto,
            onValueChange = onPesoChange,
            label = stringResource(R.string.entrenamiento_registrar_peso),
            modifier = Modifier.fillMaxWidth(),
            unit = stringResource(R.string.entrenamiento_unidad_kg),
            keyboardType = KeyboardType.Decimal,
            errorMessage = if (contenido.pesoConError) stringResource(R.string.entrenamiento_registrar_peso_error) else null,
            onNext = { focoRepeticiones.requestFocus() },
            focusRequester = focoPeso,
            // Un "0" atenuado parecería un peso cargado: vacío tiene que verse vacío.
            placeholder = null,
            accessibilityLabel = stringResource(R.string.entrenamiento_registrar_peso_cd),
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )
        if (contenido.pesoVacio) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.entrenamiento_registrar_peso_ayuda),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        GlassStepper(
            value = (pesoValido ?: 0) / 100.0,
            onValueChange = { onPesoPaso((it * 100).roundToInt()) },
            valueText = pesoValido?.let(::formatearPeso) ?: stringResource(R.string.entrenamiento_registrar_peso_sin_valor),
            valueDescription = pesoValido?.let(resources::kilosHablados)
                ?: stringResource(R.string.entrenamiento_registrar_peso_vacio),
            decreaseLabel = stringResource(R.string.entrenamiento_registrar_peso_menos),
            increaseLabel = stringResource(R.string.entrenamiento_registrar_peso_mas),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            step = PASO_DEL_PESO_KG,
            min = 0.0,
            max = LimitesEntrenamiento.PESO_CENTESIMAS_KG.last / 100.0,
            // Con fuente grande "142,5 kg" no entra: la etiqueta del campo ya dice kilos.
            unit = if (pesoValido != null && !fuenteGrande) stringResource(R.string.entrenamiento_unidad_kg) else null,
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )

        Spacer(Modifier.height(GlassSpacing.xl))
        GlassNumericField(
            value = contenido.repeticionesTexto,
            onValueChange = onRepeticionesChange,
            label = stringResource(R.string.entrenamiento_registrar_repeticiones),
            modifier = Modifier.fillMaxWidth(),
            keyboardType = KeyboardType.Number,
            errorMessage = if (contenido.repeticionesConError) {
                stringResource(R.string.entrenamiento_registrar_repeticiones_error)
            } else {
                null
            },
            focusRequester = focoRepeticiones,
            placeholder = null,
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )
        if (contenido.faltanRepeticiones) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.entrenamiento_registrar_ayuda_repeticiones),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        // Con el campo vacío el stepper parte de uno menos que el mínimo del rango y ese es también su piso:
        // el "-" queda deshabilitado y el "+" carga el mínimo.
        val valorDelStepper = contenido.repeticionesDelStepper.toDouble()
        GlassStepper(
            value = valorDelStepper,
            onValueChange = { onRepeticionesPaso(it.roundToInt()) },
            valueText = repeticiones?.toString() ?: stringResource(R.string.entrenamiento_registrar_peso_sin_valor),
            valueDescription = if (repeticiones == null) {
                stringResource(R.string.entrenamiento_registrar_repeticiones_vacias)
            } else {
                pluralStringResource(R.plurals.rutinas_repeticiones_hablado, repeticiones, repeticiones)
            },
            decreaseLabel = stringResource(R.string.entrenamiento_registrar_repeticiones_menos),
            increaseLabel = stringResource(R.string.entrenamiento_registrar_repeticiones_mas),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            min = if (repeticiones == null) valorDelStepper else LimitesEntrenamiento.REPETICIONES.first.toDouble(),
            max = LimitesEntrenamiento.REPETICIONES.last.toDouble(),
            maxFontScale = TOPE_DE_ESCALA_NUMERICA,
        )

        if (contenido.pideRir) {
            Spacer(Modifier.height(GlassSpacing.xl))
            Text(
                text = stringResource(R.string.entrenamiento_registrar_rir),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.xs))
            // Seis chips de 48 dp no entran en una fila a 320 dp con fuente grande: pasan a dos.
            // La posición ("3 de 6") la anuncia TalkBack con la información de colección: el grupo cuenta
            // los chips y cada uno dice cuál es. Visualmente pasan a dos filas, pero es una sola lista.
            val cantidadDeRir = LimitesEntrenamiento.RIR.count()
            FlowRow(
                modifier = Modifier
                    .selectableGroup()
                    .semantics { collectionInfo = CollectionInfo(rowCount = cantidadDeRir, columnCount = 1) },
                horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            ) {
                LimitesEntrenamiento.RIR.forEachIndexed { posicion, valor ->
                    val descripcion = stringResource(R.string.entrenamiento_registrar_rir_cd, valor)
                    GlassSelectionChip(
                        text = valor.toString(),
                        selected = contenido.rir == valor,
                        onClick = { onRirChange(valor) },
                        modifier = Modifier.semantics {
                            contentDescription = descripcion
                            collectionItemInfo = CollectionItemInfo(
                                rowIndex = posicion,
                                rowSpan = 1,
                                columnIndex = 0,
                                columnSpan = 1,
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(GlassSpacing.xs))
            Text(
                text = stringResource(R.string.entrenamiento_registrar_rir_ayuda),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
    Spacer(Modifier.height(GlassSpacing.xxl))
}

private fun contenidoDeEjemplo(
    pesoTexto: String = "60",
    repeticionesTexto: String = "9",
    pideRir: Boolean = true,
    errorAlGuardar: Boolean = false,
) = RegistrarSerieUiState.Contenido(
    ejercicioNombre = "Press de banca plano con barra",
    numeroDeSerie = 3,
    objetivo = ObjetivoDeEjercicio(series = 4, repeticionesMin = 8, repeticionesMax = 12),
    ultimaVez = UltimaVezDeEjercicio(6000, 10),
    nota = "Pausa de un segundo abajo",
    pideRir = pideRir,
    pesoTexto = pesoTexto,
    repeticionesTexto = repeticionesTexto,
    rir = 2,
    enfocarPeso = false,
    errorAlGuardar = errorAlGuardar,
)

@Preview(name = "Registrar serie — precargada", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarSeriePrecargadaPreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo(),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar serie — sin peso y con error al guardar", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarSerieSinPesoPreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo(pesoTexto = "", pideRir = false, errorAlGuardar = true),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar serie — fuente 200 % a 320 dp", widthDp = 320, heightDp = 780, fontScale = 2f)
@Composable
private fun RegistrarSerieFuenteGrandePreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo(pesoTexto = "1000"),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar serie — reemplazo", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarSerieReemplazoPreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo().copy(
                ejercicioNombre = "Fondos en banco",
                origen = OrigenDeEjercicio.REEMPLAZO,
                reemplazaA = "Press de banca plano con barra",
                numeroDeSerie = 1,
                nota = null,
            ),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar serie — extra sin historial", widthDp = 360, heightDp = 780)
@Composable
private fun RegistrarSerieExtraPreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo(pesoTexto = "40", repeticionesTexto = "", pideRir = false).copy(
                ejercicioNombre = "Face pull",
                origen = OrigenDeEjercicio.EXTRA,
                objetivo = null,
                numeroDeSerie = 1,
                ultimaVez = null,
                nota = null,
            ),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}

@Preview(name = "Registrar serie — extra, fuente 200 % a 320 dp", widthDp = 320, heightDp = 780, fontScale = 2f)
@Composable
private fun RegistrarSerieExtraFuenteGrandePreview() {
    GlasserTheme {
        RegistrarSerieContent(
            state = contenidoDeEjemplo(pesoTexto = "40", repeticionesTexto = "", pideRir = false).copy(
                ejercicioNombre = "Face pull",
                origen = OrigenDeEjercicio.EXTRA,
                objetivo = null,
                numeroDeSerie = 1,
                ultimaVez = null,
                nota = null,
            ),
            onCerrar = {},
            onVolverAHoy = {},
            onPesoChange = {},
            onPesoPaso = {},
            onRepeticionesChange = {},
            onRepeticionesPaso = {},
            onRirChange = {},
            onGuardar = {},
        )
    }
}
