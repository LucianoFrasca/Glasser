package com.glasser.android.feature.entrenamiento.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** El peso se guarda en centésimas de kg y se muestra con coma decimal (spec 5.8 y 6.6). */
class FormatoDePesoTest {

    @Test
    fun `formatea con coma decimal y sin ceros de mas`() {
        assertEquals("0", formatearPeso(0))
        assertEquals("60", formatearPeso(6_000))
        assertEquals("62,5", formatearPeso(6_250))
        assertEquals("62,05", formatearPeso(6_205))
        assertEquals("0,25", formatearPeso(25))
        assertEquals("999,99", formatearPeso(99_999))
    }

    @Test
    fun `interpreta coma o punto con hasta dos decimales`() {
        assertEquals(PesoTipeado.Valido(6_250), interpretarPeso("62,5"))
        assertEquals(PesoTipeado.Valido(6_250), interpretarPeso("62.5"))
        assertEquals(PesoTipeado.Valido(6_205), interpretarPeso("62,05"))
        assertEquals(PesoTipeado.Valido(6_000), interpretarPeso("60,"))
        assertEquals(PesoTipeado.Valido(50), interpretarPeso(",5"))
        assertEquals(PesoTipeado.Valido(0), interpretarPeso("0"))
    }

    @Test
    fun `vacio no es cero`() {
        assertEquals(PesoTipeado.Vacio, interpretarPeso(""))
        assertEquals(PesoTipeado.Vacio, interpretarPeso("  "))
        assertEquals(PesoTipeado.Vacio, interpretarPeso(","))
    }

    @Test
    fun `mas de dos decimales o texto que no es un numero es invalido`() {
        assertEquals(PesoTipeado.Invalido, interpretarPeso("62,555"))
        assertEquals(PesoTipeado.Invalido, interpretarPeso("6,2,5"))
        assertEquals(PesoTipeado.Invalido, interpretarPeso("abc"))
        assertEquals(PesoTipeado.Invalido, interpretarPeso("-5"))
        assertEquals(PesoTipeado.Invalido, interpretarPeso("1234567"))
    }

    @Test
    fun `un numero fuera de rango se interpreta pero lo rechaza la validacion de la serie`() {
        assertEquals(PesoTipeado.Valido(100_000), interpretarPeso("1000"))
    }
}
