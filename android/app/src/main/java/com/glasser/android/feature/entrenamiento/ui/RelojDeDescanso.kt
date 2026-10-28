package com.glasser.android.feature.entrenamiento.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.glasser.android.R
import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.LimitesDescanso
import com.glasser.android.feature.rutinas.ui.descansoHablado
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.Duration
import java.time.Instant
import java.util.Locale

private const val MILIS_POR_SEGUNDO = 1_000L

/**
 * Cuánto falta, en milisegundos, para que el número del cronómetro cambie de segundo; `null` si ya no va a
 * cambiar solo (el descanso terminó). El número muestra los segundos hacia arriba (`estadoEn`), así que
 * cambia cada vez que el restante cruza un múltiplo de 1.000 ms. Con eso la pantalla se actualiza una vez
 * por segundo, justo cuando hace falta, y no a un ritmo fijo que se desfasa del reloj.
 */
internal fun milisHastaElProximoTic(descanso: Descanso, ahora: Instant): Long? {
    val tope = minOf(descanso.total, LimitesDescanso.MAXIMO).toMillis()
    val restante = Duration.between(ahora, descanso.finEn).toMillis().coerceIn(0L, tope)
    if (restante == 0L) return null
    val resto = restante % MILIS_POR_SEGUNDO
    return if (resto == 0L) MILIS_POR_SEGUNDO else resto
}

/** "01:12": minutos y segundos con dos dígitos. Hasta "10:00". */
internal fun formatearCronometro(segundos: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", segundos / 60, segundos % 60)

/** "1 minuto 12 segundos" para TalkBack; con cero, "0 segundos" (no "sin descanso"). */
internal fun Resources.restanteHablado(segundos: Int): String =
    if (segundos <= 0) getQuantityString(R.plurals.rutinas_segundos_hablado, 0, 0) else descansoHablado(segundos)

/**
 * El restante que se lee en voz alta, redondeado hacia arriba a decenas de segundos: la descripción de
 * TalkBack cambia cada 10 s y no cada segundo, para que no se vuelva a leer sola todo el tiempo. Con 10 o menos
 * (o 0) devuelve ese valor tal cual.
 */
internal fun segundosAproximados(segundos: Int): Int = if (segundos <= 10) segundos.coerceAtLeast(0) else (segundos + 9) / 10 * 10

/**
 * Descripción de TalkBack del tiempo restante, que cambia solo en umbrales (cada 10 s, ver [segundosAproximados]).
 * Con 10 s o menos dice [poco] (fija) y con 0 usa [exacta]; el valor exacto se pide con la acción de
 * [rememberAccionDeTiempoExacto].
 */
internal fun Resources.descripcionDelRestante(
    segundos: Int,
    @StringRes aproximada: Int,
    @StringRes poco: Int,
    @StringRes exacta: Int,
): String = when {
    segundos <= 0 -> getString(exacta, restanteHablado(0))
    segundos <= 10 -> getString(poco)
    else -> getString(aproximada, restanteHablado(segundosAproximados(segundos)))
}

/**
 * Acción de accesibilidad "Escuchar el tiempo exacto": dice el restante en el momento del toque. Es la única
 * vía al valor exacto; la descripción del número no cambia por segundo.
 */
@Composable
internal fun rememberAccionDeTiempoExacto(restanteSegundos: Int): CustomAccessibilityAction {
    val view = LocalView.current
    val resources = rememberResources()
    val etiqueta = stringResource(R.string.entrenamiento_tiempo_exacto_accion)
    val restante by rememberUpdatedState(restanteSegundos)
    return remember(view, etiqueta) {
        CustomAccessibilityAction(etiqueta) {
            @Suppress("DEPRECATION")
            view.announceForAccessibility(
                resources.getString(R.string.entrenamiento_tiempo_exacto_anuncio, resources.restanteHablado(restante)),
            )
            true
        }
    }
}
