package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.serieRegistradaDePrueba
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/** Volumen total y duración del resumen (spec 8.6). */
class ResumenDeSesionTest {

    @Test
    fun `el volumen es la suma de peso por repeticiones de todas las series`() {
        val series = listOf(
            serieRegistradaDePrueba("s1", pesoCentesimasKg = 6_000, repeticiones = 10),
            serieRegistradaDePrueba("s2", pesoCentesimasKg = 6_000, repeticiones = 9, orden = 2),
            serieRegistradaDePrueba("s3", pesoCentesimasKg = 8_000, repeticiones = 12, orden = 3),
        )

        // 600 + 540 + 960 kg.
        assertEquals(2_100, volumenTotalKg(series))
    }

    @Test
    fun `una sesion sin series tiene volumen cero`() {
        assertEquals(0, volumenTotalKg(emptyList()))
    }

    @Test
    fun `una serie con peso cero no suma`() {
        val series = listOf(
            serieRegistradaDePrueba("s1", pesoCentesimasKg = 0, repeticiones = 15),
            serieRegistradaDePrueba("s2", pesoCentesimasKg = 5_000, repeticiones = 10, orden = 2),
        )

        assertEquals(500, volumenTotalKg(series))
    }

    @Test
    fun `cuenta tambien las series pendientes y las rechazadas`() {
        val series = listOf(
            serieRegistradaDePrueba("s1", pesoCentesimasKg = 1_000, repeticiones = 10, envio = EstadoEnvioSerie.ENVIADA),
            serieRegistradaDePrueba("s2", pesoCentesimasKg = 1_000, repeticiones = 10, orden = 2, envio = EstadoEnvioSerie.PENDIENTE),
            serieRegistradaDePrueba("s3", pesoCentesimasKg = 1_000, repeticiones = 10, orden = 3, envio = EstadoEnvioSerie.RECHAZADA),
        )

        assertEquals(300, volumenTotalKg(series))
    }

    @Test
    fun `se redondea al kg una sola vez al final y la mitad sube`() {
        // 62,5 kg x 1 = 62,5 kg: la mitad sube a 63.
        assertEquals(63, volumenTotalKg(listOf(serieRegistradaDePrueba("s1", pesoCentesimasKg = 6_250, repeticiones = 1))))
        // 62,49 kg x 1 = 62,49 kg: baja a 62.
        assertEquals(62, volumenTotalKg(listOf(serieRegistradaDePrueba("s1", pesoCentesimasKg = 6_249, repeticiones = 1))))
        // Dos series de 0,4 kg: redondeadas una por una darían 0; sumadas son 0,8 kg y dan 1.
        val chicas = listOf(
            serieRegistradaDePrueba("s1", pesoCentesimasKg = 40, repeticiones = 1),
            serieRegistradaDePrueba("s2", pesoCentesimasKg = 40, repeticiones = 1, orden = 2),
        )
        assertEquals(1, volumenTotalKg(chicas))
    }

    @Test
    fun `el volumen maximo posible no desborda`() {
        // 200 series de 999,99 kg x 100 repeticiones.
        val series = (1..200).map { serieRegistradaDePrueba("s$it", pesoCentesimasKg = 99_999, repeticiones = 100, orden = it) }

        assertEquals(19_999_800, volumenTotalKg(series))
    }

    @Test
    fun `la duracion es la diferencia entre el cierre y el inicio`() {
        val inicio = Instant.parse("2026-10-26T17:30:00Z")

        assertEquals(Duration.ofMinutes(52), duracionDeSesion(inicio, inicio.plus(Duration.ofMinutes(52))))
        assertEquals(Duration.ZERO, duracionDeSesion(inicio, inicio))
    }

    @Test
    fun `si el reloj se corrio y da negativa la duracion es cero`() {
        val inicio = Instant.parse("2026-10-26T17:30:00Z")

        assertEquals(Duration.ZERO, duracionDeSesion(inicio, inicio.minusSeconds(30)))
    }
}
