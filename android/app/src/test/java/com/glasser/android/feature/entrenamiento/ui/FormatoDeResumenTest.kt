package com.glasser.android.feature.entrenamiento.ui

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

/** El volumen con punto de miles y la duración partida en minutos u horas (spec 8.8). */
class FormatoDeResumenTest {

    @Test
    fun `el volumen lleva punto de miles desde los cuatro digitos`() {
        assertEquals("0", formatearVolumen(0))
        assertEquals("999", formatearVolumen(999))
        assertEquals("1.000", formatearVolumen(1_000))
        assertEquals("4.320", formatearVolumen(4_320))
        assertEquals("12.345", formatearVolumen(12_345))
        assertEquals("123.456", formatearVolumen(123_456))
        assertEquals("1.234.567", formatearVolumen(1_234_567))
        assertEquals("19.999.800", formatearVolumen(19_999_800))
    }

    @Test
    fun `menos de un minuto es menos de un minuto`() {
        assertEquals(DuracionDelResumen.MenosDeUnMinuto, duracionDelResumen(Duration.ZERO))
        assertEquals(DuracionDelResumen.MenosDeUnMinuto, duracionDelResumen(Duration.ofSeconds(59)))
    }

    @Test
    fun `de uno a cincuenta y nueve minutos son minutos redondeados hacia abajo`() {
        assertEquals(DuracionDelResumen.Minutos(1), duracionDelResumen(Duration.ofSeconds(60)))
        assertEquals(DuracionDelResumen.Minutos(52), duracionDelResumen(Duration.ofMinutes(52).plusSeconds(59)))
        assertEquals(DuracionDelResumen.Minutos(59), duracionDelResumen(Duration.ofMinutes(59).plusSeconds(59)))
    }

    @Test
    fun `desde sesenta minutos son horas y minutos`() {
        assertEquals(DuracionDelResumen.HorasYMinutos(1, 0), duracionDelResumen(Duration.ofMinutes(60)))
        assertEquals(DuracionDelResumen.HorasYMinutos(1, 5), duracionDelResumen(Duration.ofMinutes(65)))
        assertEquals(DuracionDelResumen.HorasYMinutos(2, 30), duracionDelResumen(Duration.ofMinutes(150)))
    }
}
