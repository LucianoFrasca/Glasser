package com.glasser.android.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Envía la cola de salida. Toda la lógica está en [ProcesadorOutbox] (testeable sin Android); el
 * worker solo traduce su resultado para WorkManager. Lo usan el trabajo único y el periódico que
 * programa [ProgramadorSync].
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted contexto: Context,
    @Assisted parametros: WorkerParameters,
    private val procesador: ProcesadorOutbox,
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result = when (accionTrasProcesar(procesador.procesar(), runAttemptCount)) {
        AccionDelWorker.TERMINAR -> Result.success()
        AccionDelWorker.REINTENTAR -> Result.retry()
        AccionDelWorker.ABANDONAR -> Result.failure()
    }
}

internal enum class AccionDelWorker { TERMINAR, REINTENTAR, ABANDONAR }

/**
 * Tope de ejecuciones seguidas con fallos reintentables. Con backoff exponencial desde 30 s, la
 * décima llega unas 4 horas después de la primera. Al abandonar, la fila sigue PENDIENTE: la retoman
 * el trabajo periódico, el próximo registro o la próxima apertura de la app (D-55).
 */
internal const val MAX_EJECUCIONES = 10

/** [intentoActual] es `runAttemptCount`: 0 en la primera ejecución. */
internal fun accionTrasProcesar(resultado: ResultadoProceso, intentoActual: Int): AccionDelWorker = when (resultado) {
    ResultadoProceso.TERMINADO -> AccionDelWorker.TERMINAR
    ResultadoProceso.REINTENTAR ->
        if (intentoActual + 1 >= MAX_EJECUCIONES) AccionDelWorker.ABANDONAR else AccionDelWorker.REINTENTAR
}
