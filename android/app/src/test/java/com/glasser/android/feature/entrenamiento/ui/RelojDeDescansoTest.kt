package com.glasser.android.feature.entrenamiento.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El tiempo que lee TalkBack cambia por decenas de segundos, no por segundo (spec 7.9). */
class RelojDeDescansoTest {

    @Test
    fun `dentro de una misma decena el valor leido es el mismo`() {
        assertEquals(listOf(80), (71..80).map(::segundosAproximados).distinct())
        assertEquals(listOf(20), (11..20).map(::segundosAproximados).distinct())
    }

    @Test
    fun `una descripcion por decena en vez de una por segundo`() {
        val distintas = (11..600).map(::segundosAproximados).distinct()

        assertEquals(59, distintas.size)
        assertTrue(distintas.all { it % 10 == 0 })
    }

    @Test
    fun `con diez segundos o menos queda el valor exacto y con cero no baja de cero`() {
        assertEquals(10, segundosAproximados(10))
        assertEquals(7, segundosAproximados(7))
        assertEquals(0, segundosAproximados(0))
        assertEquals(0, segundosAproximados(-3))
    }
}
