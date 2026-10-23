package com.glasser.android.core.sync

import org.junit.Assert.assertEquals
import org.junit.Test

/** Cómo traduce el worker el resultado de [ProcesadorOutbox] para WorkManager. */
class SyncWorkerTest {

    @Test
    fun `cola vacia o terminada es exito`() {
        assertEquals(AccionDelWorker.TERMINAR, accionTrasProcesar(ResultadoProceso.TERMINADO, intentoActual = 0))
        assertEquals(AccionDelWorker.TERMINAR, accionTrasProcesar(ResultadoProceso.TERMINADO, intentoActual = 50))
    }

    @Test
    fun `un fallo reintentable pide reintento con backoff hasta el tope de ejecuciones`() {
        for (intento in 0 until MAX_EJECUCIONES - 1) {
            assertEquals(AccionDelWorker.REINTENTAR, accionTrasProcesar(ResultadoProceso.REINTENTAR, intento))
        }
        assertEquals(
            AccionDelWorker.ABANDONAR,
            accionTrasProcesar(ResultadoProceso.REINTENTAR, intentoActual = MAX_EJECUCIONES - 1),
        )
    }
}
