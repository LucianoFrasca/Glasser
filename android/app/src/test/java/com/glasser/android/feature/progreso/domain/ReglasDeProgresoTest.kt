package com.glasser.android.feature.progreso.domain

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas puras del progreso: kg con 1 decimal de 20 a 500 (D-114), fechas (D-115) y variaciones del peso. */
class ReglasDeProgresoTest {

    private val hoy = LocalDate.of(2026, 10, 30)

    @Test
    fun losKgEnterosOConUnDecimalPasanADecimas() {
        assertEquals(725, decimasDeKg(BigDecimal("72.5")).getOrThrow())
        assertEquals(720, decimasDeKg(BigDecimal("72")).getOrThrow())
        // 72,50 tiene un decimal significativo: vale, como en el backend.
        assertEquals(725, decimasDeKg(BigDecimal("72.50")).getOrThrow())
        assertEquals(200, decimasDeKg(BigDecimal("20")).getOrThrow())
        assertEquals(5_000, decimasDeKg(BigDecimal("500.0")).getOrThrow())
    }

    @Test
    fun masDeUnDecimalOFueraDeRangoNoSeGuardan() {
        assertTrue(decimasDeKg(BigDecimal("72.55")).exceptionOrNull() is ErrorDeProgreso.PesoConDemasiadosDecimales)
        assertTrue(decimasDeKg(BigDecimal("19.9")).exceptionOrNull() is ErrorDeProgreso.PesoFueraDeRango)
        assertTrue(decimasDeKg(BigDecimal("500.1")).exceptionOrNull() is ErrorDeProgreso.PesoFueraDeRango)
        assertTrue(decimasDeKg(BigDecimal("-72")).exceptionOrNull() is ErrorDeProgreso.PesoFueraDeRango)
    }

    @Test
    fun elPesoVaDeHoyASieteDiasAtras() {
        assertNull(validarFechaDePeso(hoy, hoy, hoy))
        assertNull(validarFechaDePeso(hoy.minusDays(7), hoy, hoy))
        assertTrue(validarFechaDePeso(hoy.minusDays(8), hoy, hoy) is ErrorDeProgreso.FechaFueraDeRango)
        assertTrue(validarFechaDePeso(hoy.plusDays(1), hoy, hoy) is ErrorDeProgreso.FechaFueraDeRango)
    }

    @Test
    fun conUtcAdelantadoLaVentanaSeAcortaComoEnElBackend() {
        // 22:00 en Argentina: en UTC ya es mañana. Hoy vale; hace 7 días en el celular ya son 8 en UTC.
        val hoyUtc = hoy.plusDays(1)

        assertNull(validarFechaDePeso(hoy, hoy, hoyUtc))
        assertNull(validarFechaDePeso(hoy.minusDays(6), hoy, hoyUtc))
        assertTrue(validarFechaDePeso(hoy.minusDays(7), hoy, hoyUtc) is ErrorDeProgreso.FechaFueraDeRango)
        // Nunca después de hoy en el celular, aunque en UTC ya sea ese día.
        assertTrue(validarFechaDePeso(hoyUtc, hoy, hoyUtc) is ErrorDeProgreso.FechaFueraDeRango)
    }

    @Test
    fun laFotoVaDe2020AHoy() {
        assertNull(validarFechaDeFoto(hoy, hoy))
        assertNull(validarFechaDeFoto(LocalDate.of(2020, 1, 1), hoy))
        assertTrue(validarFechaDeFoto(LocalDate.of(2019, 12, 31), hoy) is ErrorDeProgreso.FechaFueraDeRango)
        assertTrue(validarFechaDeFoto(hoy.plusDays(1), hoy) is ErrorDeProgreso.FechaFueraDeRango)
    }

    private fun peso(dia: Int, decimas: Int) = RegistroDePeso("p-$dia", LocalDate.of(2026, 10, dia), decimas, EstadoDePeso.ENVIADO)

    @Test
    fun elActualEsElMasRecienteYLasVariacionesSonContraElPrimeroYElAnterior() {
        val progreso = progresoDePeso(listOf(peso(20, 750), peso(28, 725), peso(24, 740)))

        assertEquals(listOf("p-28", "p-24", "p-20"), progreso.historial.map { it.id })
        assertEquals("p-28", progreso.actual?.id)
        assertEquals(-25, progreso.variacionDesdeInicioDecimas)
        assertEquals(-15, progreso.variacionDesdeAnteriorDecimas)
    }

    @Test
    fun conUnSoloPesoNoHayVariacionYSinPesosNoHayActual() {
        val uno = progresoDePeso(listOf(peso(28, 725)))
        val ninguno = progresoDePeso(emptyList())

        assertEquals("p-28", uno.actual?.id)
        assertNull(uno.variacionDesdeInicioDecimas)
        assertNull(uno.variacionDesdeAnteriorDecimas)
        assertNull(ninguno.actual)
        assertEquals(emptyList<RegistroDePeso>(), ninguno.historial)
    }
}
