package com.glasser.android.feature.rutinas.ui

import android.content.res.Resources
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassIconButton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo que el aviso "quitado" ofrece "deshacer". */
private const val MILISEGUNDOS_DESHACER = 5_000L

/** "Día 2" o, si el coach le puso nombre, "Día 2 · Espalda". La numeración sigue la posición. */
internal fun Resources.etiquetaDia(posicion: Int, nombre: String): String =
    if (esNombreDeDiaPorDefecto(nombre)) {
        getString(R.string.rutinas_dia_etiqueta, posicion)
    } else {
        getString(R.string.rutinas_dia_etiqueta_nombre, posicion, nombre.trim())
    }

/** Solo "Día 2", sin el nombre. */
internal fun Resources.numeroDeDia(posicion: Int): String = getString(R.string.rutinas_dia_etiqueta, posicion)

/** "1 min 30 s", "45 s", "2 min" o "Sin descanso". */
internal fun Resources.descansoCorto(segundos: Int): String {
    val minutos = segundos / 60
    val resto = segundos % 60
    return when {
        segundos <= 0 -> getString(R.string.rutinas_descanso_ninguno)
        minutos == 0 -> getString(R.string.rutinas_descanso_seg, resto)
        resto == 0 -> getString(R.string.rutinas_descanso_min, minutos)
        else -> getString(R.string.rutinas_descanso_min_seg, minutos, resto)
    }
}

/** Lo mismo para TalkBack: "1 minuto 30 segundos". */
internal fun Resources.descansoHablado(segundos: Int): String {
    val minutos = segundos / 60
    val resto = segundos % 60
    if (segundos <= 0) return getString(R.string.rutinas_descanso_ninguno_hablado)
    return buildList {
        if (minutos > 0) add(getQuantityString(R.plurals.rutinas_minutos_hablado, minutos, minutos))
        if (resto > 0) add(getQuantityString(R.plurals.rutinas_segundos_hablado, resto, resto))
    }.joinToString(" ")
}

/** Los recursos, releídos cuando cambia la configuración (idioma, escala de fuente, tema). */
@Composable
@Suppress("LocalContextResourcesRead") // Se lee LocalConfiguration justamente para refrescar los recursos.
internal fun rememberResources(): Resources {
    LocalConfiguration.current
    return LocalContext.current.resources
}

@Composable
internal fun etiquetaDia(posicion: Int, nombre: String): String =
    rememberResources().etiquetaDia(posicion, nombre)

/**
 * Muestra el aviso "quitado" con "deshacer" durante 5 segundos cada vez que el ViewModel lo pide.
 * Si el coach toca "deshacer", llama a [onDeshacer].
 */
@Composable
internal fun AvisosDeBaja(
    eventos: Flow<RutinaEvento>,
    snackbarHostState: SnackbarHostState,
    onDeshacer: () -> Unit,
) {
    val mensajeDia = stringResource(R.string.rutinas_dia_quitado)
    val mensajeEjercicio = stringResource(R.string.rutinas_ejercicio_quitado)
    val accion = stringResource(R.string.rutinas_deshacer)
    val deshacer by rememberUpdatedState(onDeshacer)
    LaunchedEffect(eventos) {
        eventos.collect { evento ->
            val mensaje = when (evento) {
                RutinaEvento.DiaQuitado -> mensajeDia
                RutinaEvento.EjercicioQuitado -> mensajeEjercicio
            }
            val resultado = withTimeoutOrNull(MILISEGUNDOS_DESHACER) {
                snackbarHostState.showSnackbar(
                    message = mensaje,
                    actionLabel = accion,
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (resultado == SnackbarResult.ActionPerformed) deshacer()
        }
    }
}

/** Tic leve y anuncio por TalkBack después de mover un elemento de lugar. */
@Composable
internal fun rememberAvisoDeMovimiento(haptic: HapticFeedback, view: View = LocalView.current): (String) -> Unit {
    return { mensaje ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        @Suppress("DEPRECATION")
        view.announceForAccessibility(mensaje)
    }
}

/** Subir, bajar y quitar: tres botones de 48 dp con 8 dp entre áreas, que pasan de fila si no entran. */
@Composable
internal fun AccionesDeFila(
    descripcionSubir: String,
    descripcionBajar: String,
    descripcionQuitar: String,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
    modifier: Modifier = Modifier,
    puedeQuitar: Boolean = true,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
    ) {
        GlassIconButton(
            icon = R.drawable.ic_arrow_up,
            contentDescription = descripcionSubir,
            onClick = onSubir,
            enabled = puedeSubir,
        )
        GlassIconButton(
            icon = R.drawable.ic_arrow_down,
            contentDescription = descripcionBajar,
            onClick = onBajar,
            enabled = puedeBajar,
        )
        GlassIconButton(
            icon = R.drawable.ic_trash,
            contentDescription = descripcionQuitar,
            onClick = onQuitar,
            enabled = puedeQuitar,
        )
    }
}

/**
 * Las mismas tres acciones como acciones personalizadas de TalkBack, para llegar a ellas desde la
 * tarjeta sin recorrer los botones. Solo incluye las que se pueden hacer.
 */
internal fun accionesDeAccesibilidad(
    descripcionSubir: String,
    descripcionBajar: String,
    descripcionQuitar: String,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
    puedeQuitar: Boolean = true,
): List<CustomAccessibilityAction> = buildList {
    if (puedeSubir) add(CustomAccessibilityAction(descripcionSubir) { onSubir(); true })
    if (puedeBajar) add(CustomAccessibilityAction(descripcionBajar) { onBajar(); true })
    if (puedeQuitar) add(CustomAccessibilityAction(descripcionQuitar) { onQuitar(); true })
}

/** Spinner centrado con un texto debajo, para el estado de carga. */
@Composable
internal fun CargandoConTexto(texto: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(GlassSpacing.xxxl))
        CircularProgressIndicator(modifier = Modifier.size(40.dp), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(GlassSpacing.l))
        Text(
            text = texto,
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}
