package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.testutil.PRESS_BANCA
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormularioEjercicioTest {

    private val alta = FormularioEjercicio.alta(PRESS_BANCA)

    @Test
    fun `el alta arranca con los valores iniciales y sin cambios`() {
        assertEquals(LimitesRutina.SERIES_INICIAL, alta.series)
        assertEquals(LimitesRutina.REPETICIONES_INICIAL, alta.repeticiones)
        assertEquals(LimitesRutina.DESCANSO_SEGUNDOS_INICIAL, alta.descansoSegundos)
        assertEquals("", alta.cargaTexto)
        assertFalse(alta.pideRir)
        assertFalse(alta.esEdicion)
        assertFalse(alta.hayCambios)
        assertEquals(BorradorEjercicio.nuevo(PRESS_BANCA), alta.aBorradorEjercicio())
    }

    @Test
    fun `cambiar un valor marca cambios y volver al original los quita`() {
        val modificado = alta.conSeries(5)
        assertTrue(modificado.hayCambios)
        assertFalse(modificado.conSeries(LimitesRutina.SERIES_INICIAL).hayCambios)
    }

    @Test
    fun `los valores de los steppers se acotan a los rangos`() {
        assertEquals(LimitesRutina.SERIES.last, alta.conSeries(99).series)
        assertEquals(LimitesRutina.SERIES.first, alta.conSeries(0).series)
        assertEquals(LimitesRutina.REPETICIONES.last, alta.conRepeticiones(500).repeticiones)
        assertEquals(LimitesRutina.DESCANSO_SEGUNDOS.last, alta.conDescanso(9999).descansoSegundos)
        assertEquals(0, alta.conDescanso(-15).descansoSegundos)
    }

    @Test
    fun `carga vacia o en cero es sin carga sugerida`() {
        assertNull(alta.conCarga("").aBorradorEjercicio()?.cargaSugeridaKg)
        assertNull(alta.conCarga("0").aBorradorEjercicio()?.cargaSugeridaKg)
        assertNull(alta.conCarga("0,0").aBorradorEjercicio()?.cargaSugeridaKg)
        assertTrue(alta.conCarga("0").esValido)
    }

    @Test
    fun `la carga acepta coma o punto decimal`() {
        assertEquals(62.5, alta.conCarga("62,5").aBorradorEjercicio()?.cargaSugeridaKg)
        assertEquals(62.5, alta.conCarga("62.5").aBorradorEjercicio()?.cargaSugeridaKg)
        assertEquals(999.99, alta.conCarga("999,99").aBorradorEjercicio()?.cargaSugeridaKg)
    }

    @Test
    fun `la carga fuera de rango o con tres decimales es invalida y no se puede confirmar`() {
        listOf("1000", "62,555", ".").forEach { texto ->
            val formulario = alta.conCarga(texto)
            assertTrue("'$texto' debería ser inválida", formulario.cargaInvalida)
            assertFalse(formulario.esValido)
            assertNull(formulario.aBorradorEjercicio())
            assertTrue(formulario.hayCambios)
        }
    }

    @Test
    fun `el campo de carga ignora lo que no es numero`() {
        assertEquals("12,5", alta.conCarga("1a2,5x").cargaTexto)
        assertEquals("5", alta.conCarga("-5").cargaTexto)
        assertEquals(7, alta.conCarga("123456789").cargaTexto.length)
    }

    @Test
    fun `la edicion precarga los valores del ejercicio incluida la carga`() {
        val existente = BorradorEjercicio(PRESS_BANCA, 4, 8, 8, 150, 62.5, true, nota = "Pausa abajo")
        val edicion = FormularioEjercicio.edicion(2, existente)

        assertTrue(edicion.esEdicion)
        assertEquals(2, edicion.indiceEnEdicion)
        assertEquals("62,5", edicion.cargaTexto)
        assertEquals(existente, edicion.aBorradorEjercicio())
        assertFalse(edicion.hayCambios)
        assertNotNull(edicion.conPideRir(false).aBorradorEjercicio())
        assertTrue(edicion.conPideRir(false).hayCambios)
    }

    @Test
    fun `una carga entera se muestra sin decimales`() {
        assertEquals("60", FormularioEjercicio.edicion(0, BorradorEjercicio(PRESS_BANCA, 3, 10, 10, 90, 60.0, false)).cargaTexto)
    }
}
