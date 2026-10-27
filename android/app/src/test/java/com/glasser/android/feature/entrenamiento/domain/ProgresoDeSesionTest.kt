package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.serieRegistradaDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Progreso de la sesión y ejercicio actual (spec 3.4 y 5.3). */
class ProgresoDeSesionTest {

    private val ejercicios = listOf(
        ejercicioDeSesionDePrueba("er1", series = 3),
        ejercicioDeSesionDePrueba("er2", series = 2),
        ejercicioDeSesionDePrueba("er3", series = 1),
    )

    @Test
    fun `sin series el actual es el primero y faltan todas`() {
        val progreso = progresoDeSesion(ejercicios, emptyList())

        assertEquals(0, progreso.indiceDelActual)
        assertEquals(6, progreso.seriesPlanificadas)
        assertEquals(6, progreso.seriesQueFaltan)
        assertEquals(0, progreso.seriesRegistradas)
    }

    @Test
    fun `el actual es el primero en orden de rutina con series sin completar`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            serieRegistradaDePrueba("b1", "er2", orden = 4)

        val progreso = progresoDeSesion(ejercicios, series)

        assertEquals(listOf(3, 1, 0), progreso.ejercicios.map { it.seriesHechas })
        assertTrue(progreso.ejercicios[0].completo)
        assertFalse(progreso.ejercicios[1].completo)
        assertEquals(1, progreso.indiceDelActual)
        assertEquals(2, progreso.seriesQueFaltan)
    }

    @Test
    fun `registrar en otro ejercicio no cambia el actual mientras el primero siga incompleto`() {
        val series = listOf(serieRegistradaDePrueba("c1", "er3", orden = 1))

        val progreso = progresoDeSesion(ejercicios, series)

        assertEquals(0, progreso.indiceDelActual)
        assertTrue(progreso.ejercicios[2].completo)
    }

    @Test
    fun `con todo hecho no hay actual y no falta nada`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 4) } +
            serieRegistradaDePrueba("c1", "er3", orden = 6)

        val progreso = progresoDeSesion(ejercicios, series)

        assertNull(progreso.indiceDelActual)
        assertEquals(0, progreso.seriesQueFaltan)
        assertEquals(6, progreso.seriesRegistradas)
    }

    @Test
    fun `las series extra cuentan como registradas pero no compensan lo que falta en otro ejercicio`() {
        val series = List(5) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) }

        val progreso = progresoDeSesion(ejercicios, series)

        assertEquals(5, progreso.seriesRegistradas)
        assertEquals(3, progreso.seriesQueFaltan)
        assertEquals(0, progreso.ejercicios[0].faltan)
        assertEquals(1, progreso.indiceDelActual)
    }

    @Test
    fun `una serie rechazada o pendiente cuenta como hecha`() {
        val series = listOf(
            serieRegistradaDePrueba("a1", "er1", orden = 1, envio = EstadoEnvioSerie.RECHAZADA),
            serieRegistradaDePrueba("a2", "er1", orden = 2, envio = EstadoEnvioSerie.PENDIENTE),
        )

        assertEquals(2, progresoDeSesion(ejercicios, series).ejercicios[0].seriesHechas)
    }
}
