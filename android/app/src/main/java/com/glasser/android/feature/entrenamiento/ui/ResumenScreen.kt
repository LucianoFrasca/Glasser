package com.glasser.android.feature.entrenamiento.ui

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Pantalla Resumen: lo que se hizo en el entrenamiento que se acaba de finalizar (spec §8). [onListo] lleva
 * a Hoy y también es lo que hace el atrás del sistema. Vibra una vez al abrirse, ya con el contenido.
 */
@Composable
fun ResumenScreen(
    onListo: () -> Unit,
    viewModel: ResumenViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val hayContenido = state is ResumenUiState.Contenido
    // Se recuerda entre recreaciones de la pantalla (rotación, cambio de tema): vibra una vez por apertura.
    var yaVibro by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(hayContenido) {
        if (hayContenido && !yaVibro) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            yaVibro = true
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPantallaVisible() }
    BackHandler(onBack = onListo)

    ResumenContent(state = state, onListo = onListo)
}

@Composable
fun ResumenContent(
    state: ResumenUiState,
    onListo: () -> Unit,
) {
    val contenido = state as? ResumenUiState.Contenido
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE

    GlassScreen(
        topBar = { GlassTopBar(title = stringResource(R.string.entrenamiento_resumen_titulo)) },
        bottomBar = {
            // Con fuente grande el botón pasa dentro del scroll, para que la barra del pie no se coma la pantalla.
            if (contenido != null && !fuenteGrande) PieDeAccionPrimaria { BotonListo(onListo) }
        },
    ) {
        when (state) {
            ResumenUiState.Cargando -> Unit
            ResumenUiState.NoDisponible -> ErrorAlAbrirEntrenamiento(onVolverAHoy = onListo)
            is ResumenUiState.Contenido -> {
                CuerpoDelResumen(contenido = state, apilar = fuenteGrande)
                if (fuenteGrande) {
                    Spacer(Modifier.height(GlassSpacing.l))
                    BotonListo(onListo)
                }
                Spacer(Modifier.height(GlassSpacing.xxl))
            }
        }
    }
}

@Composable
private fun BotonListo(onListo: () -> Unit) {
    GlassPrimaryButton(
        text = stringResource(R.string.entrenamiento_resumen_listo),
        onClick = onListo,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** El titular, la tarjeta con las tres cifras y la línea de sincronización. [apilar] pone Series y Duración una debajo de la otra. */
@Composable
private fun CuerpoDelResumen(contenido: ResumenUiState.Contenido, apilar: Boolean) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = contenido.nombre
            ?.let { stringResource(R.string.entrenamiento_resumen_titular, it) }
            ?: stringResource(R.string.entrenamiento_resumen_titular_sin_nombre),
        style = MaterialTheme.typography.headlineLarge,
        color = colors.textPrimary,
    )
    Text(
        text = etiquetaDia(contenido.posicionDelDia, contenido.nombreDelDia),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(GlassSpacing.l))

    GlassCard {
        Metrica(
            etiqueta = stringResource(R.string.entrenamiento_resumen_volumen_etiqueta),
            valor = stringResource(R.string.entrenamiento_resumen_volumen_valor, formatearVolumen(contenido.volumenKg)),
            descripcion = pluralStringResource(
                R.plurals.entrenamiento_resumen_volumen_hablado,
                contenido.volumenKg,
                contenido.volumenKg,
            ),
            grande = true,
        )
        Spacer(Modifier.height(GlassSpacing.l))
        val series: @Composable () -> Unit = {
            Metrica(
                etiqueta = stringResource(R.string.entrenamiento_resumen_series_etiqueta),
                valor = contenido.series.toString(),
                descripcion = stringResource(R.string.entrenamiento_resumen_series_hablado, contenido.series),
                grande = false,
            )
        }
        val duracion: @Composable () -> Unit = {
            Metrica(
                etiqueta = stringResource(R.string.entrenamiento_resumen_duracion_etiqueta),
                valor = resources.textoDeDuracion(contenido.duracion),
                descripcion = resources.getString(
                    R.string.entrenamiento_resumen_duracion_hablado,
                    resources.duracionHablada(contenido.duracion),
                ),
                grande = false,
            )
        }
        if (apilar) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.l)) {
                series()
                duracion()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GlassSpacing.l),
            ) {
                Column(modifier = Modifier.weight(1f)) { series() }
                Column(modifier = Modifier.weight(1f)) { duracion() }
            }
        }
    }

    textoDeVariaciones(contenido.ejerciciosCambiados, contenido.ejerciciosExtra)?.let { texto ->
        Spacer(Modifier.height(GlassSpacing.m))
        Text(text = texto, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }

    if (contenido.seriesRechazadas > 0) {
        Spacer(Modifier.height(GlassSpacing.m))
        GlassErrorBanner(
            message = pluralStringResource(
                R.plurals.entrenamiento_resumen_error,
                contenido.seriesRechazadas,
                contenido.seriesRechazadas,
            ),
        )
    }
    contenido.envio?.let { envio ->
        Spacer(Modifier.height(GlassSpacing.m))
        Text(
            text = stringResource(envio.texto()),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

/** Una cifra con su etiqueta: un solo foco para TalkBack, que lee [descripcion]. */
@Composable
private fun Metrica(etiqueta: String, valor: String, descripcion: String, grande: Boolean) {
    val colors = GlasserTheme.colors
    Column(modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = descripcion }) {
        Text(text = etiqueta, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        Text(
            text = valor,
            style = if (grande) GlasserTheme.typography.numeralLarge else GlasserTheme.typography.numeralMedium,
            color = colors.textPrimary,
        )
    }
}

/**
 * "Hiciste 1 ejercicio cambiado y 2 ejercicios extra. Tu rutina sigue igual." (spec 13.6): solo menciona lo que
 * hubo y deja claro que la rutina no cambió. `null` si no hubo ninguno de los dos.
 */
@Composable
private fun textoDeVariaciones(cambiados: Int, extras: Int): String? {
    val textoCambiados = if (cambiados > 0) {
        pluralStringResource(R.plurals.entrenamiento_resumen_cambiados, cambiados, cambiados)
    } else {
        null
    }
    val textoExtras = if (extras > 0) {
        pluralStringResource(R.plurals.entrenamiento_resumen_extras, extras, extras)
    } else {
        null
    }
    return when {
        textoCambiados != null && textoExtras != null ->
            stringResource(R.string.entrenamiento_resumen_variaciones_ambas, textoCambiados, textoExtras)
        textoCambiados != null -> stringResource(R.string.entrenamiento_resumen_variaciones_una, textoCambiados)
        textoExtras != null -> stringResource(R.string.entrenamiento_resumen_variaciones_una, textoExtras)
        else -> null
    }
}

private fun EnvioDelResumen.texto(): Int = when (this) {
    EnvioDelResumen.ENVIADO -> R.string.entrenamiento_resumen_envio_ok
    EnvioDelResumen.GUARDADO_SIN_CONEXION -> R.string.entrenamiento_resumen_envio_sin_conexion
    EnvioDelResumen.ENVIANDO -> R.string.entrenamiento_resumen_envio_enviando
}

/** "52 min", "1 h 5 min" o "Menos de 1 min". */
private fun Resources.textoDeDuracion(duracion: DuracionDelResumen): String = when (duracion) {
    DuracionDelResumen.MenosDeUnMinuto -> getString(R.string.entrenamiento_resumen_duracion_menos_de_un_minuto)
    is DuracionDelResumen.Minutos -> getString(R.string.entrenamiento_resumen_duracion_minutos, duracion.minutos)
    is DuracionDelResumen.HorasYMinutos ->
        getString(R.string.entrenamiento_resumen_duracion_horas, duracion.horas, duracion.minutos)
}

/** "52 minutos", "1 hora y 5 minutos" o "menos de 1 minuto", para TalkBack. */
private fun Resources.duracionHablada(duracion: DuracionDelResumen): String = when (duracion) {
    DuracionDelResumen.MenosDeUnMinuto -> getString(R.string.entrenamiento_resumen_menos_de_un_minuto_hablado)
    is DuracionDelResumen.Minutos ->
        getQuantityString(R.plurals.rutinas_minutos_hablado, duracion.minutos, duracion.minutos)
    is DuracionDelResumen.HorasYMinutos -> getString(
        R.string.entrenamiento_resumen_horas_y_minutos_hablado,
        getQuantityString(R.plurals.entrenamiento_resumen_horas_hablado, duracion.horas, duracion.horas),
        getQuantityString(R.plurals.rutinas_minutos_hablado, duracion.minutos, duracion.minutos),
    )
}

private fun resumenDeEjemplo(
    series: Int = 12,
    volumenKg: Int = 4_320,
    duracion: DuracionDelResumen = DuracionDelResumen.Minutos(52),
    seriesRechazadas: Int = 0,
    envio: EnvioDelResumen? = EnvioDelResumen.GUARDADO_SIN_CONEXION,
    ejerciciosCambiados: Int = 1,
    ejerciciosExtra: Int = 2,
) = ResumenUiState.Contenido(
    nombre = "Tomás",
    posicionDelDia = 1,
    nombreDelDia = "Pecho y tríceps",
    volumenKg = volumenKg,
    series = series,
    duracion = duracion,
    seriesRechazadas = seriesRechazadas,
    envio = envio,
    ejerciciosCambiados = ejerciciosCambiados,
    ejerciciosExtra = ejerciciosExtra,
)

@Preview(name = "Resumen — contenido", widthDp = 360, heightDp = 640)
@Composable
private fun ResumenContenidoPreview() {
    GlasserTheme { ResumenContent(state = resumenDeEjemplo(), onListo = {}) }
}

@Preview(name = "Resumen — fuente 200 % a 320 dp, con series rechazadas", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun ResumenFuenteGrandePreview() {
    GlasserTheme {
        ResumenContent(
            state = resumenDeEjemplo(
                duracion = DuracionDelResumen.HorasYMinutos(1, 5),
                seriesRechazadas = 2,
                envio = null,
            ),
            onListo = {},
        )
    }
}

@Preview(name = "Resumen — sin series", widthDp = 360, heightDp = 640)
@Composable
private fun ResumenSinSeriesPreview() {
    GlasserTheme {
        ResumenContent(
            state = resumenDeEjemplo(
                series = 0,
                volumenKg = 0,
                duracion = DuracionDelResumen.MenosDeUnMinuto,
                envio = EnvioDelResumen.ENVIADO,
                ejerciciosCambiados = 0,
                ejerciciosExtra = 0,
            ),
            onListo = {},
        )
    }
}

@Preview(name = "Resumen — no disponible", widthDp = 360, heightDp = 480)
@Composable
private fun ResumenNoDisponiblePreview() {
    GlasserTheme { ResumenContent(state = ResumenUiState.NoDisponible, onListo = {}) }
}
