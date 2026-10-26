package com.glasser.android.core.sync

import java.time.Duration
import java.time.Instant

/*
 * Retención de filas de la cola para poder deshacer un registro (D-77). Una serie recién registrada
 * entra con `elegibleDesde = creadoEn + VENTANA_DESHACER + MARGEN_DESHACER`: el alumno puede deshacerla
 * durante la ventana y la cola no la envía antes de que termine el margen. El margen separa los dos
 * plazos para que un deshacer en el último instante no se cruce con un envío ya en vuelo.
 */

/** Tiempo durante el que el alumno puede deshacer un registro recién hecho. */
internal val VENTANA_DESHACER: Duration = Duration.ofSeconds(10)

/** Separación entre el fin de la ventana de deshacer y el momento en que la fila se puede enviar. */
internal val MARGEN_DESHACER: Duration = Duration.ofSeconds(1)

/**
 * Tope de retención. Si a una fila le falta más que esto para ser elegible, el reloj del teléfono
 * retrocedió (por ejemplo, una hora cambiada a mano) y la fila se trata como elegible: un reloj
 * corrido no puede trabar la cola ni dejar deshacer un registro viejo.
 */
internal val RETENCION_MAXIMA: Duration = Duration.ofMinutes(1)

/** `elegibleDesde` de la fila de un registro que se puede deshacer, creado en [creadoEn]. */
fun elegibleDesdeParaDeshacer(creadoEn: Instant): Instant = creadoEn + VENTANA_DESHACER + MARGEN_DESHACER

/**
 * Si la fila todavía no se puede enviar en [ahora]: tiene `elegibleDesde`, no llegó y le falta como
 * mucho [RETENCION_MAXIMA]. Una fila sin `elegibleDesde` nunca está retenida.
 */
fun OutboxEntity.estaRetenida(ahora: Instant): Boolean {
    val elegibleDesde = elegibleDesdeMillis ?: return false
    val falta = elegibleDesde - ahora.toEpochMilli()
    return falta > 0 && falta <= RETENCION_MAXIMA.toMillis()
}
