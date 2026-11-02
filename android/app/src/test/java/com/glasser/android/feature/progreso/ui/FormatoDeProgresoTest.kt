package com.glasser.android.feature.progreso.ui

import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoDeProgresoTest {

    @Test
    fun `los kilos se escriben con coma y sin cero de mas`() {
        assertEquals("72", formatearKg(720))
        assertEquals("72,5", formatearKg(725))
        assertEquals("20", formatearKg(200))
        assertEquals("0,5", formatearKg(5))
        assertEquals("500", formatearKg(5_000))
    }

    @Test
    fun `el campo de peso interpreta coma punto y vacio`() {
        assertEquals(KgTipeado.Numero(BigDecimal("72.5")), interpretarKg("72,5"))
        assertEquals(KgTipeado.Numero(BigDecimal("72.5")), interpretarKg("72.5"))
        assertEquals(KgTipeado.Numero(BigDecimal("72")), interpretarKg("72"))
        assertEquals(KgTipeado.Vacio, interpretarKg("   "))
        assertEquals(KgTipeado.Invalido, interpretarKg("7a"))
    }

    @Test
    fun `la grilla pasa de 3 a 2 columnas cuando la celda no llega a 96 dp`() {
        assertEquals(3, columnasDeLaGrilla(anchoDisponible = 320.dp, escalaDeFuente = 1f))
        assertEquals(2, columnasDeLaGrilla(anchoDisponible = 280.dp, escalaDeFuente = 1f))
    }

    @Test
    fun `con la fuente grande la grilla tiene 2 columnas aunque haya ancho`() {
        assertEquals(2, columnasDeLaGrilla(anchoDisponible = 600.dp, escalaDeFuente = 1.5f))
        assertEquals(2, columnasDeLaGrilla(anchoDisponible = 320.dp, escalaDeFuente = 2f))
    }

    @Test
    fun `el dia de la semana y el mes salen en espanol`() {
        assertEquals("30 oct", fechaCorta(LocalDate.of(2026, 10, 30)).removeSuffix("."))
        assertEquals("30 de octubre de 2026", fechaLarga(LocalDate.of(2026, 10, 30)))
    }
}
