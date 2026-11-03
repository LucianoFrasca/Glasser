package com.glasser.android.feature.engagement.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** La semana empieza el lunes (D-156) y la última cerrada es la anterior a la que está en curso (D-163). */
class EngagementTest {

    @Test
    fun elLunesDeUnaFechaEsElDeSuSemana() {
        assertEquals(LocalDate.parse("2026-10-26"), lunesDe(LocalDate.parse("2026-10-26")))
        assertEquals(LocalDate.parse("2026-10-26"), lunesDe(LocalDate.parse("2026-11-01")))
    }

    @Test
    fun laUltimaSemanaCerradaEsLaAnteriorALaEnCurso() {
        assertEquals(LocalDate.parse("2026-10-26"), ultimaSemanaCerrada(LocalDate.parse("2026-11-02")))
        assertEquals(LocalDate.parse("2026-10-26"), ultimaSemanaCerrada(LocalDate.parse("2026-11-08")))
    }
}
