package com.glasser.android.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import javax.inject.Inject

/**
 * Programa el envío de la cola de salida con WorkManager (D-55). Las llamadas no bloquean: solo
 * registran el trabajo, que corre cuando hay red y sobrevive al cierre de la app y al reinicio.
 */
interface ProgramadorSync {

    /**
     * Encola el trabajo único `sync` para que corra en cuanto haya red. Si ya había uno pendiente o
     * en curso, lo reemplaza: nunca hay dos. Se llama al terminar la transacción que encoló una fila
     * (nunca dentro) y al abrir la app.
     */
    fun sincronizarAhora()

    /** [sincronizarAhora] y además el trabajo periódico, si no estaba. Al iniciar sesión de alumno. */
    fun programar()

    /** Cancela el trabajo único y el periódico. Al cerrar sesión: las filas quedan en la cola. */
    fun cancelar()
}

class ProgramadorSyncWorkManager @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : ProgramadorSync {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(contexto)

    private val conRed = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun sincronizarAhora() {
        val pedido = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_INICIAL)
            .build()
        workManager.enqueueUniqueWork(TRABAJO_SYNC, ExistingWorkPolicy.REPLACE, pedido)
    }

    override fun programar() {
        sincronizarAhora()
        val periodico = PeriodicWorkRequestBuilder<SyncWorker>(INTERVALO_PERIODICO)
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_INICIAL)
            .build()
        // KEEP: si ya estaba programado no se reinicia su intervalo.
        workManager.enqueueUniquePeriodicWork(TRABAJO_SYNC_PERIODICO, ExistingPeriodicWorkPolicy.KEEP, periodico)
    }

    override fun cancelar() {
        workManager.cancelUniqueWork(TRABAJO_SYNC)
        workManager.cancelUniqueWork(TRABAJO_SYNC_PERIODICO)
    }

    private companion object {
        const val TRABAJO_SYNC = "sync"
        const val TRABAJO_SYNC_PERIODICO = "sync-periodico"
        val BACKOFF_INICIAL: Duration = Duration.ofSeconds(30)
        val INTERVALO_PERIODICO: Duration = Duration.ofHours(1)
    }
}
