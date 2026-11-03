package com.glasser.android.core.sync

import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cuándo avisa el worker que la cola quedó vacía (D-170). */
class AlVaciarLaColaTest {

    private val avisos = mutableListOf<String>()
    private val oyente = AlVaciarLaCola { avisos += "racha" }

    @Test
    fun avisaSoloSiLaPasadaTerminoConLaMismaSesion() = runTest {
        avisarSiLaColaQuedoVacia(ResultadoProceso.Terminado, mismaSesion = true, setOf(oyente))
        avisarSiLaColaQuedoVacia(ResultadoProceso.Terminado, mismaSesion = false, setOf(oyente))
        avisarSiLaColaQuedoVacia(ResultadoProceso.Reintentar, mismaSesion = true, setOf(oyente))
        avisarSiLaColaQuedoVacia(ResultadoProceso.Esperar(Instant.EPOCH), mismaSesion = true, setOf(oyente))

        assertEquals(listOf("racha"), avisos)
    }

    @Test
    fun unOyenteQueFallaNoFrenaALosDemas() = runTest {
        val queFalla = AlVaciarLaCola { error("falla") }

        avisarSiLaColaQuedoVacia(ResultadoProceso.Terminado, mismaSesion = true, linkedSetOf(queFalla, oyente))

        assertEquals(listOf("racha"), avisos)
    }
}
