package com.glasser.android.core.sync

import kotlinx.coroutines.CancellationException

/**
 * Algo que corre cuando una pasada de [SyncWorker] deja la cola sin pendientes para la misma sesión con la que
 * empezó. Cada funcionalidad registra el suyo con `@IntoSet` (D-170): por ejemplo, la racha se vuelve a pedir
 * porque lo que se acaba de enviar puede haberla movido. Es mejor esfuerzo: no puede hacer fallar la sincronización.
 */
fun interface AlVaciarLaCola {
    suspend fun colaVacia()
}

/**
 * Avisa a [oyentes] si la pasada terminó con la cola vacía ([resultado] `Terminado`) y la sesión no cambió. Un
 * oyente que falla no impide que corran los demás ni cambia el resultado del worker.
 */
internal suspend fun avisarSiLaColaQuedoVacia(
    resultado: ResultadoProceso,
    mismaSesion: Boolean,
    oyentes: Set<AlVaciarLaCola>,
) {
    if (resultado != ResultadoProceso.Terminado || !mismaSesion) return
    for (oyente in oyentes) {
        try {
            oyente.colaVacia()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Mejor esfuerzo: el próximo vaciado o la próxima apertura de la pantalla lo vuelven a intentar.
        }
    }
}
