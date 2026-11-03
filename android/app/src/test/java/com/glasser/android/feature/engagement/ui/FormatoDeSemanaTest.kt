package com.glasser.android.feature.engagement.ui

import java.time.Duration
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoDeSemanaTest {

    @Test
    fun `la antiguedad se redondea hacia abajo como la dice la tarjeta`() {
        assertEquals(Antiguedad.MenosDeUnMinuto, antiguedadDe(Duration.ofSeconds(59)))
        assertEquals(Antiguedad.MenosDeUnMinuto, antiguedadDe(Duration.ofSeconds(-30)))
        assertEquals(Antiguedad.Minutos(1), antiguedadDe(Duration.ofSeconds(60)))
        assertEquals(Antiguedad.Minutos(59), antiguedadDe(Duration.ofMinutes(59)))
        assertEquals(Antiguedad.Horas(3), antiguedadDe(Duration.ofHours(3).plusMinutes(40)))
        assertEquals(Antiguedad.Ayer, antiguedadDe(Duration.ofHours(30)))
        assertEquals(Antiguedad.Dias(2), antiguedadDe(Duration.ofHours(49)))
    }

    @Test
    fun `las centesimas se escriben con coma, sin ceros de mas y sin signo`() {
        assertEquals("0,8", formatearCentesimas(-80))
        assertEquals("0,75", formatearCentesimas(75))
        assertEquals("12", formatearCentesimas(1200))
        assertEquals("0,05", formatearCentesimas(5))
    }

    @Test
    fun `el volumen se redondea a kilos enteros con punto de miles`() {
        assertEquals("12.450", formatearVolumen(1_245_000))
        assertEquals("13", formatearVolumen(1_250))
        assertEquals("0", formatearVolumen(0))
    }

    @Test
    fun `la ultima cerrada es una semana atras y cada semana anterior suma una`() {
        val ultima = LocalDate.of(2026, 10, 26)
        assertEquals(1, semanasAtras(ultima, ultima))
        assertEquals(3, semanasAtras(ultima, ultima.minusWeeks(2)))
    }
}
