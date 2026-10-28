package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.planificado
import com.glasser.android.testutil.reemplazo
import com.glasser.android.testutil.serieDeExtra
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

    @Test
    fun `la siguiente es la proxima serie del ejercicio actual`() {
        val series = List(2) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) }

        assertEquals(SiguienteSerie("er1", numero = 3, de = 3), progresoDeSesion(ejercicios, series).siguiente)
    }

    @Test
    fun `al completar un ejercicio la siguiente es la primera del que sigue`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) }

        assertEquals(SiguienteSerie("er2", numero = 1, de = 2), progresoDeSesion(ejercicios, series).siguiente)
    }

    @Test
    fun `con todo hecho no hay siguiente`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 4) } +
            serieRegistradaDePrueba("c1", "er3", orden = 6)

        assertNull(progresoDeSesion(ejercicios, series).siguiente)
    }

    @Test
    fun `tras una serie la siguiente es la de ese mismo ejercicio si sigue incompleto aunque haya uno anterior sin terminar`() {
        // El alumno hizo una serie de er1 y una de er2: los dos siguen incompletos y la última fue de er2.
        val series = listOf(serieRegistradaDePrueba("a1", "er1", orden = 1)) +
            serieRegistradaDePrueba("b1", "er2", orden = 2)

        val progreso = progresoDeSesion(ejercicios, series)

        assertEquals(SiguienteSerie("er1", numero = 2, de = 3), progreso.siguiente)
        assertEquals(SiguienteSerie("er2", numero = 2, de = 2), progreso.siguienteTras("er2"))
    }

    @Test
    fun `tras completar un ejercicio la siguiente es el primero incompleto`() {
        val series = List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 1) }

        val progreso = progresoDeSesion(ejercicios, series)

        assertEquals(SiguienteSerie("er1", numero = 1, de = 3), progreso.siguienteTras("er2"))
    }

    @Test
    fun `tras una serie de un ejercicio que no es de la copia del dia la siguiente es el primero incompleto`() {
        assertEquals(SiguienteSerie("er1", numero = 1, de = 3), progresoDeSesion(ejercicios, emptyList()).siguienteTras("otro"))
    }

    @Test
    fun `con todo hecho no hay siguiente tras ninguna serie`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 4) } +
            serieRegistradaDePrueba("c1", "er3", orden = 6)

        assertNull(progresoDeSesion(ejercicios, series).siguienteTras("er2"))
    }

    @Test
    fun `tras una serie por encima del objetivo con algo pendiente la siguiente es el primero incompleto`() {
        val series = List(4) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) }

        assertEquals(SiguienteSerie("er2", numero = 1, de = 2), progresoDeSesion(ejercicios, series).siguienteTras("er1"))
    }

    @Test
    fun `tras una serie por encima del objetivo con el dia completo la siguiente es otra de ese ejercicio, sin total`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 4) } +
            serieRegistradaDePrueba("c1", "er3", orden = 6) +
            serieRegistradaDePrueba("a3", "er1", orden = 7)

        val progreso = progresoDeSesion(ejercicios, series)

        // Como tras una serie de un extra (spec 13.5): "Siguiente: Serie 5 (extra)".
        assertEquals(SiguienteSerie("er1", numero = 5, de = null), progreso.siguienteTras("er1"))
        // La que cumplió su objetivo no tiene siguiente.
        assertNull(progreso.siguienteTras("er3"))
    }

    // ---- reemplazos y extras (D-96) ----

    private val conExtra = ejercicios + extraDePrueba("x", ejercicioId = "cat-remo")

    @Test
    fun `un extra no tiene objetivo, no suma a lo que falta y nunca es el actual`() {
        val series = List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1) } +
            List(2) { serieRegistradaDePrueba("b$it", "er2", orden = it + 4) } +
            serieRegistradaDePrueba("c1", "er3", orden = 6)

        val progreso = progresoDeSesion(conExtra, series)

        assertEquals(ProgresoDeEjercicio("x", seriesObjetivo = null, seriesHechas = 0), progreso.ejercicios[3])
        assertFalse(progreso.ejercicios[3].completo)
        assertEquals(0, progreso.ejercicios[3].faltan)
        assertEquals(6, progreso.seriesPlanificadas)
        assertEquals(0, progreso.seriesQueFaltan)
        assertNull(progreso.indiceDelActual)
        assertNull(progreso.siguiente)
    }

    @Test
    fun `tras una serie de un extra la siguiente es la suya, sin total`() {
        val series = listOf(serieDeExtra("x1", ejercicioId = "cat-remo", orden = 1))

        val progreso = progresoDeSesion(conExtra, series)

        assertEquals(1, progreso.ejercicios[3].seriesHechas)
        assertEquals(SiguienteSerie("x", numero = 2, de = null), progreso.siguienteTras("x"))
        assertEquals(SiguienteSerie("er1", numero = 1, de = 3), progreso.siguiente)
    }

    @Test
    fun `una serie de un extra no cuenta para un planificado del mismo ejercicio y al reves`() {
        // El extra es el mismo ejercicio del catálogo que er1: las series se separan por el planificado.
        val mismoEjercicio = ejercicios + extraDePrueba("x", ejercicioId = "cat-er1")
        val series = listOf(
            serieRegistradaDePrueba("a1", "er1", orden = 1),
            serieDeExtra("x1", ejercicioId = "cat-er1", orden = 2),
        )

        val progreso = progresoDeSesion(mismoEjercicio, series)

        assertEquals(listOf(1, 0, 0, 1), progreso.ejercicios.map { it.seriesHechas })
    }

    @Test
    fun `las series de un reemplazo cuentan para el planificado que ocupa`() {
        val conReemplazo = ejerciciosDeLaSesion(
            planificados = listOf(planificado("er1", series = 2)),
            cambios = listOf(reemplazo("er1", ejercicioId = "cat-remo", seriesObjetivo = 2)),
        )
        val series = listOf(serieRegistradaDePrueba("a1", "er1", orden = 1).copy(ejercicioId = "cat-remo"))

        val progreso = progresoDeSesion(conReemplazo, series)

        assertEquals(ProgresoDeEjercicio("er1", seriesObjetivo = 2, seriesHechas = 1), progreso.ejercicios.single())
        assertEquals(SiguienteSerie("er1", numero = 2, de = 2), progreso.siguienteTras("er1"))
    }
}
