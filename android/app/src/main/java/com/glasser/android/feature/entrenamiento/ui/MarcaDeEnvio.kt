package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.core.sync.MARGEN_DESHACER
import com.glasser.android.core.sync.VENTANA_DESHACER
import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import java.time.Duration
import java.time.Instant

/** Qué dice la fila de una serie sobre su envío (spec 0.5 y 5.5). Una serie sincronizada no dice nada. */
enum class MarcaDeEnvio { NINGUNA, SIN_ENVIAR, NO_SE_PUDO_ENVIAR }

/**
 * Antirrebote de "Sin enviar" (spec 0.5): la marca aparece recién si pasaron 5 s sin sincronizar, para
 * que con señal no parpadee.
 */
internal val ANTIRREBOTE_SIN_ENVIAR: Duration = Duration.ofSeconds(5)

/**
 * Cuánto tarda en aparecer la fila de pendiente de Hoy (spec 0.5) desde que algo pasa a estar pendiente: lo
 * que la cola retiene para deshacer más el antirrebote ([ANTIRREBOTE_SIN_ENVIAR]), el mismo plazo que una
 * serie tarda en mostrar "Sin enviar" en Sesión. Hoy no ve cuándo se guardó cada serie, solo cuántas hay.
 */
internal val RETARDO_DE_PENDIENTE_EN_HOY: Duration = VENTANA_DESHACER + MARGEN_DESHACER + ANTIRREBOTE_SIN_ENVIAR

/**
 * Desde cuándo una serie pendiente muestra "Sin enviar". Los 5 s se cuentan desde que la serie sale de
 * la retención para deshacer (la cola la retiene 11 s, `Retencion.kt`) y no desde que se guardó: con
 * señal, una serie recién guardada no muestra "Sin enviar" mientras espera.
 */
internal fun instanteDeMarcaSinEnviar(serie: SerieRegistrada): Instant =
    elegibleDesdeParaDeshacer(serie.realizadaEn) + ANTIRREBOTE_SIN_ENVIAR

/** La marca de [serie] en [ahora]. */
internal fun marcaDeEnvio(serie: SerieRegistrada, ahora: Instant): MarcaDeEnvio = when (serie.envio) {
    EstadoEnvioSerie.ENVIADA -> MarcaDeEnvio.NINGUNA
    EstadoEnvioSerie.RECHAZADA -> MarcaDeEnvio.NO_SE_PUDO_ENVIAR
    EstadoEnvioSerie.PENDIENTE ->
        if (ahora < instanteDeMarcaSinEnviar(serie)) MarcaDeEnvio.NINGUNA else MarcaDeEnvio.SIN_ENVIAR
}

/**
 * Cuánto falta para que alguna serie pendiente pase a mostrar "Sin enviar", o `null` si ninguna lo va
 * a hacer sola (las que ya la muestran, las enviadas y las rechazadas no cambian con el tiempo). Sirve
 * para volver a pintar justo cuando hace falta, sin consultar el reloj cada segundo.
 */
internal fun tiempoHastaLaProximaMarca(series: List<SerieRegistrada>, ahora: Instant): Duration? =
    series
        .filter { it.envio == EstadoEnvioSerie.PENDIENTE }
        .map { Duration.between(ahora, instanteDeMarcaSinEnviar(it)) }
        .filter { !it.isNegative && !it.isZero }
        .minOrNull()
