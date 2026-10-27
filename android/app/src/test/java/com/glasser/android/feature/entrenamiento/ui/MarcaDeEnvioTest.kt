package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.testutil.serieRegistradaDePrueba
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Antirrebote de "Sin enviar" (spec 0.5): 5 s desde que la serie sale de la retención para deshacer. */
class MarcaDeEnvioTest {

    private val guardada = Instant.parse("2026-10-26T18:00:00Z")
    private val pendiente = serieRegistradaDePrueba("s1", realizadaEn = guardada, envio = EstadoEnvioSerie.PENDIENTE)

    @Test
    fun `la marca aparece 5 segundos despues de salir de la retencion y no de guardarse`() {
        val saleDeLaRetencion = elegibleDesdeParaDeshacer(guardada)
        val marcaDesde = saleDeLaRetencion + Duration.ofSeconds(5)

        assertEquals(marcaDesde, instanteDeMarcaSinEnviar(pendiente))
        // 11 s de retención + 5 s de antirrebote: 16 s después de guardarla.
        assertEquals(guardada + Duration.ofSeconds(16), marcaDesde)
    }

    @Test
    fun `durante la retencion y el antirrebote una serie pendiente no dice nada`() {
        listOf(0L, 5L, 11L, 15L).forEach { segundos ->
            assertEquals(
                "a los $segundos s",
                MarcaDeEnvio.NINGUNA,
                marcaDeEnvio(pendiente, guardada + Duration.ofSeconds(segundos)),
            )
        }
    }

    @Test
    fun `pasados los 16 segundos sin sincronizar dice sin enviar`() {
        assertEquals(MarcaDeEnvio.SIN_ENVIAR, marcaDeEnvio(pendiente, guardada + Duration.ofSeconds(16)))
        assertEquals(MarcaDeEnvio.SIN_ENVIAR, marcaDeEnvio(pendiente, guardada + Duration.ofMinutes(10)))
    }

    @Test
    fun `una serie enviada nunca lleva marca`() {
        val enviada = pendiente.copy(envio = EstadoEnvioSerie.ENVIADA)

        assertEquals(MarcaDeEnvio.NINGUNA, marcaDeEnvio(enviada, guardada + Duration.ofHours(1)))
    }

    @Test
    fun `una serie rechazada dice que no se pudo enviar enseguida, sin antirrebote`() {
        val rechazada = pendiente.copy(envio = EstadoEnvioSerie.RECHAZADA)

        assertEquals(MarcaDeEnvio.NO_SE_PUDO_ENVIAR, marcaDeEnvio(rechazada, guardada))
    }

    @Test
    fun `cuanto falta para la proxima marca es el de la serie pendiente que antes la cumple`() {
        val otra = serieRegistradaDePrueba("s2", orden = 2, realizadaEn = guardada + Duration.ofSeconds(30))

        val falta = tiempoHastaLaProximaMarca(listOf(otra, pendiente), guardada + Duration.ofSeconds(10))

        assertEquals(Duration.ofSeconds(6), falta)
    }

    @Test
    fun `no falta nada si ninguna serie va a cambiar sola`() {
        val enviada = serieRegistradaDePrueba("s2", orden = 2, envio = EstadoEnvioSerie.ENVIADA)
        val rechazada = serieRegistradaDePrueba("s3", orden = 3, envio = EstadoEnvioSerie.RECHAZADA)
        val yaMarcada = pendiente

        val ahora = guardada + Duration.ofMinutes(1)

        assertNull(tiempoHastaLaProximaMarca(listOf(enviada, rechazada, yaMarcada), ahora))
        assertNull(tiempoHastaLaProximaMarca(emptyList(), ahora))
    }
}
