package com.glasser.android.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.glasser.android.core.sync.ProgramadorSyncWorkManager.Companion.TRABAJO_SYNC
import com.glasser.android.core.sync.ProgramadorSyncWorkManager.Companion.TRABAJO_SYNC_DIFERIDO
import com.glasser.android.core.sync.ProgramadorSyncWorkManager.Companion.TRABAJO_SYNC_PERIODICO
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Programación real con WorkManager (D-54: sin `work-testing`). Usa la instancia de la app, que ya la
 * inicializa al arrancar con su configuración (la limpieza sin sesión llama a `cancelar()`), así que no
 * se puede inicializar otra. Para que ningún worker llegue a correr durante el test, todo trabajo
 * se encola con una demora larga: se mira solo cómo queda programado.
 */
@RunWith(AndroidJUnit4::class)
class ProgramadorSyncTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val workManager = WorkManager.getInstance(contexto)
    private val programador = ProgramadorSyncWorkManager(contexto)

    @Before
    @After
    fun limpiar() {
        workManager.cancelAllWork().result.get()
        workManager.pruneWork().result.get()
    }

    private fun trabajos(nombre: String): List<WorkInfo> = workManager.getWorkInfosForUniqueWork(nombre).get()

    @Test
    fun sincronizarEnDejaElTrabajoDiferidoEncoladoConSuDemoraYConRed() {
        programador.sincronizarEn(Duration.ofMinutes(10))

        val trabajo = trabajos(TRABAJO_SYNC_DIFERIDO).single()
        assertEquals(WorkInfo.State.ENQUEUED, trabajo.state)
        assertEquals(Duration.ofMinutes(10).toMillis(), trabajo.initialDelayMillis)
        assertEquals(NetworkType.CONNECTED, trabajo.constraints.requiredNetworkType)
        // No toca el trabajo único `sync`: el worker que lo llama no se cancela a sí mismo.
        assertTrue(trabajos(TRABAJO_SYNC).isEmpty())
    }

    @Test
    fun sincronizarEnDosVecesDejaUnSoloTrabajoDiferidoEncolado() {
        programador.sincronizarEn(Duration.ofMinutes(10))
        programador.sincronizarEn(Duration.ofMinutes(20))

        val encolados = trabajos(TRABAJO_SYNC_DIFERIDO).filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(listOf(Duration.ofMinutes(20).toMillis()), encolados.map { it.initialDelayMillis })
    }

    @Test
    fun cancelarCancelaElTrabajoUnicoElDiferidoYElPeriodico() {
        // `sync` y el periódico se encolan con demora (no con `programar()`, que encola `sync` sin
        // demora): con red, el worker podría terminar antes de cancelarlo.
        workManager.enqueueUniqueWork(
            TRABAJO_SYNC,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(Duration.ofHours(1)).build(),
        ).result.get()
        workManager.enqueueUniquePeriodicWork(
            TRABAJO_SYNC_PERIODICO,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(Duration.ofHours(1)).setInitialDelay(Duration.ofHours(1)).build(),
        ).result.get()
        programador.sincronizarEn(Duration.ofMinutes(10))
        for (nombre in listOf(TRABAJO_SYNC, TRABAJO_SYNC_DIFERIDO, TRABAJO_SYNC_PERIODICO)) {
            assertEquals(nombre, listOf(WorkInfo.State.ENQUEUED), trabajos(nombre).map { it.state })
        }

        programador.cancelar()

        for (nombre in listOf(TRABAJO_SYNC, TRABAJO_SYNC_DIFERIDO, TRABAJO_SYNC_PERIODICO)) {
            assertEquals(nombre, listOf(WorkInfo.State.CANCELLED), trabajos(nombre).map { it.state })
        }
    }
}
