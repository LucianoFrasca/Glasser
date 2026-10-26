package com.glasser.android.core.sync

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cómo traduce el worker el resultado de [ProcesadorOutbox] para WorkManager. */
class SyncWorkerTest {

    private val ahora = Instant.parse("2026-10-24T10:00:00Z")

    private fun accionPara(resultado: ResultadoProceso, intentoActual: Int = 0, mismaSesion: Boolean = true) =
        accionTrasProcesar(resultado, intentoActual, ahora, mismaSesion)

    @Test
    fun `cola vacia o terminada es exito`() {
        assertEquals(AccionDelWorker.Terminar, accionPara(ResultadoProceso.Terminado, intentoActual = 0))
        assertEquals(AccionDelWorker.Terminar, accionPara(ResultadoProceso.Terminado, intentoActual = 50))
    }

    @Test
    fun `un fallo reintentable pide reintento con backoff hasta el tope de ejecuciones`() {
        for (intento in 0 until MAX_EJECUCIONES - 1) {
            assertEquals(AccionDelWorker.Reintentar, accionPara(ResultadoProceso.Reintentar, intento))
        }
        assertEquals(
            AccionDelWorker.Abandonar,
            accionPara(ResultadoProceso.Reintentar, intentoActual = MAX_EJECUCIONES - 1),
        )
    }

    @Test
    fun `una fila retenida programa la proxima pasada para cuando sea elegible`() {
        val hasta = ahora.plusMillis(10_500)

        val accion = accionPara(ResultadoProceso.Esperar(hasta))

        assertEquals(AccionDelWorker.ProgramarEn(Duration.ofMillis(10_500)), accion)
    }

    @Test
    fun `esperar no cuenta como fallo aunque el worker venga de varios reintentos`() {
        val accion = accionPara(ResultadoProceso.Esperar(ahora.plusSeconds(3)), MAX_EJECUCIONES - 1)

        assertEquals(AccionDelWorker.ProgramarEn(Duration.ofSeconds(3)), accion)
    }

    @Test
    fun `si el instante ya paso se programa sin demora`() {
        val accion = accionPara(ResultadoProceso.Esperar(ahora.minusMillis(5)))

        assertEquals(AccionDelWorker.ProgramarEn(Duration.ZERO), accion)
    }

    @Test
    fun `si la sesion cambio durante la pasada no se programa nada`() {
        val accion = accionPara(ResultadoProceso.Esperar(ahora.plusSeconds(3)), mismaSesion = false)

        assertEquals(AccionDelWorker.Terminar, accion)
    }
}
