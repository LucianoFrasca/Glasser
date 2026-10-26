package com.glasser.android.core.sync

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetencionTest {

    private val elegibleDesde = Instant.ofEpochMilli(100_000L)

    private fun fila(elegibleDesde: Instant?) = OutboxEntity.nueva(
        alumnoId = "alumno-1",
        tipoOperacion = "PRUEBA",
        entidad = "PRUEBA",
        entidadId = "registro-1",
        payload = "{}",
        creadoEn = Instant.ofEpochMilli(89_000L),
        elegibleDesde = elegibleDesde,
    )

    @Test
    fun `las constantes dejan deshacer 10 s y retienen la fila 11 s`() {
        assertEquals(10_000L, VENTANA_DESHACER.toMillis())
        assertEquals(1_000L, MARGEN_DESHACER.toMillis())
        assertEquals(60_000L, RETENCION_MAXIMA.toMillis())
    }

    @Test
    fun `un registro que se puede deshacer es elegible 11 s despues de creado`() {
        assertEquals(Instant.ofEpochMilli(100_000L), elegibleDesdeParaDeshacer(Instant.ofEpochMilli(89_000L)))
    }

    @Test
    fun `una fila sin elegibleDesde nunca esta retenida`() {
        assertFalse(fila(elegibleDesde = null).estaRetenida(Instant.ofEpochMilli(0L)))
    }

    @Test
    fun `esta retenida hasta un milisegundo antes de elegibleDesde`() {
        assertTrue(fila(elegibleDesde).estaRetenida(elegibleDesde.minusMillis(1)))
        assertTrue(fila(elegibleDesde).estaRetenida(elegibleDesde.minus(VENTANA_DESHACER).minus(MARGEN_DESHACER)))
    }

    @Test
    fun `deja de estar retenida justo en elegibleDesde y despues`() {
        assertFalse(fila(elegibleDesde).estaRetenida(elegibleDesde))
        assertFalse(fila(elegibleDesde).estaRetenida(elegibleDesde.plusSeconds(3_600)))
    }

    @Test
    fun `con el reloj retrocedido justo hasta la retencion maxima sigue retenida`() {
        assertTrue(fila(elegibleDesde).estaRetenida(elegibleDesde.minus(RETENCION_MAXIMA)))
    }

    @Test
    fun `con el reloj retrocedido mas que la retencion maxima se trata como elegible`() {
        assertFalse(fila(elegibleDesde).estaRetenida(elegibleDesde.minus(RETENCION_MAXIMA).minusMillis(1)))
        assertFalse(fila(elegibleDesde).estaRetenida(elegibleDesde.minusSeconds(86_400)))
    }
}
