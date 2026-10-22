package com.glasser.android.feature.rutinas.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NombreDeDiaTest {

    @Test
    fun `reconoce los nombres por defecto`() {
        assertTrue(esNombreDeDiaPorDefecto("Día 1"))
        assertTrue(esNombreDeDiaPorDefecto(" Día 12 "))
        assertFalse(esNombreDeDiaPorDefecto("Día 1 de piernas"))
        assertFalse(esNombreDeDiaPorDefecto("Piernas"))
        assertFalse(esNombreDeDiaPorDefecto("Día"))
    }

    @Test
    fun `elige el primer numero libre sin distinguir mayusculas`() {
        assertEquals("Día 1", nombreDeDiaPorDefecto(emptyList()))
        assertEquals("Día 2", nombreDeDiaPorDefecto(listOf("Día 1")))
        assertEquals("Día 1", nombreDeDiaPorDefecto(listOf("Día 3", "Piernas")))
        assertEquals("Día 3", nombreDeDiaPorDefecto(listOf("día 1", "DÍA 2")))
    }
}
