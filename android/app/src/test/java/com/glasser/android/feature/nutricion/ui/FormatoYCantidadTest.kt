package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.testutil.alimentoPlanificadoDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatoYCantidadTest {

    @Test
    fun `los miles llevan punto y los valores en centesimas se redondean al entero`() {
        assertEquals("0", conMiles(0))
        assertEquals("860", conMiles(860))
        assertEquals("1.240", conMiles(1_240))
        assertEquals("1.234.567", conMiles(1_234_567))
        assertEquals("1.240", enteroConMiles(123_950))
        assertEquals("125", enteroConMiles(12_450))
        assertEquals("124", enteroConMiles(12_449))
    }

    @Test
    fun `una cantidad se escribe con coma y sin ceros de mas`() {
        assertEquals("150", formatearCentesimas(15_000))
        assertEquals("1,5", formatearCentesimas(150))
        assertEquals("1,25", formatearCentesimas(125))
        assertEquals("0,05", formatearCentesimas(5))
        assertEquals("10", formatearCentesimas(1_000))
    }

    @Test
    fun `se interpreta con coma o punto y con hasta dos decimales`() {
        assertEquals(15_000L, interpretarCentesimas("150"))
        assertEquals(150L, interpretarCentesimas("1,5"))
        assertEquals(150L, interpretarCentesimas(" 1.5 "))
        assertEquals(5L, interpretarCentesimas("0,05"))
        assertEquals(50L, interpretarCentesimas(",5"))
        assertNull(interpretarCentesimas(""))
        assertNull(interpretarCentesimas(","))
        assertNull(interpretarCentesimas("1,234"))
        assertNull(interpretarCentesimas("1,2,3"))
        assertNull(interpretarCentesimas("-5"))
        assertNull(interpretarCentesimas("12 g"))
        assertNull(interpretarCentesimas("123456789"))
    }

    @Test
    fun `una porcion que dice cuanto pesa se edita en gramos y cualquier otra en porciones`() {
        assertEquals(UnidadDeCantidad.GRAMOS, alimentoPlanificadoDePrueba("a").unidad)
        assertEquals(UnidadDeCantidad.GRAMOS, alimentoPlanificadoDePrueba("a", porcionDescripcion = "100g").unidad)
        assertEquals(UnidadDeCantidad.GRAMOS, alimentoPlanificadoDePrueba("a", porcionDescripcion = "1 g", porcionGramosCentesimas = 100).unidad)
        assertEquals(
            UnidadDeCantidad.PORCIONES,
            alimentoPlanificadoDePrueba("a", porcionDescripcion = "1 unidad", porcionGramosCentesimas = 12_000).unidad,
        )
        assertEquals(
            UnidadDeCantidad.PORCIONES,
            alimentoPlanificadoDePrueba("a", porcionDescripcion = "1 taza (240 g)", porcionGramosCentesimas = 24_000).unidad,
        )
        // Dice 100 g pero no se sabe cuánto pesa: no se asume nada.
        assertEquals(UnidadDeCantidad.PORCIONES, alimentoPlanificadoDePrueba("a", porcionGramosCentesimas = 0).unidad)
    }

    @Test
    fun `los gramos y las porciones se convierten en las dos direcciones`() {
        val pollo = alimentoPlanificadoDePrueba("a", cantidadCentesimas = 150)
        assertEquals(15_000L, pollo.enUnidadVisible(150))
        assertEquals(150L, pollo.enPorciones(15_000))

        val queso = alimentoPlanificadoDePrueba("b", porcionDescripcion = "30 g", porcionGramosCentesimas = 3_000, cantidadCentesimas = 100)
        assertEquals(3_000L, queso.enUnidadVisible(100))
        // 45 g de una porción de 30 g son 1,5 porciones.
        assertEquals(150L, queso.enPorciones(4_500))

        val banana = alimentoPlanificadoDePrueba("c", porcionDescripcion = "1 unidad", porcionGramosCentesimas = 12_000, cantidadCentesimas = 200)
        assertEquals(200L, banana.enUnidadVisible(200))
        assertEquals(200L, banana.enPorciones(200))
    }

    @Test
    fun `lo asignado sin tocar conserva la cantidad exacta aunque los gramos no la representen`() {
        // 33 g de porción y 1,5 porciones son 49,5 g: el texto "49,5" tiene que volver a 1,5 porciones exactas.
        val raro = alimentoPlanificadoDePrueba("a", porcionDescripcion = "33 g", porcionGramosCentesimas = 3_300, cantidadCentesimas = 150)
        val enEdicion = AlimentoEnEdicion.de(raro)

        assertEquals("49,5", enEdicion.cantidadTexto)
        assertEquals(150L, enEdicion.cantidadCentesimas)
        assertEquals(raro.macros, enEdicion.macros)
    }

    @Test
    fun `un alimento editado calcula cantidad por macros de la porcion`() {
        val pollo = alimentoPlanificadoDePrueba("a", cantidadCentesimas = 150)
        val doscientos = AlimentoEnEdicion(pollo, "200")

        assertEquals(200L, doscientos.cantidadCentesimas)
        assertEquals(33_000L, doscientos.macros?.kcalCentesimas)
    }

    @Test
    fun `sin los macros de la porcion no se puede calcular otra cantidad pero si la asignada`() {
        val sinPorcion = alimentoPlanificadoDePrueba("a", macrosPorcion = null)

        assertEquals(sinPorcion.macros, AlimentoEnEdicion.de(sinPorcion).macros)
        assertNull(AlimentoEnEdicion(sinPorcion, "200").macros)
    }

    @Test
    fun `la modalidad se deduce de lo que hizo el alumno`() {
        val pollo = alimentoPlanificadoDePrueba("pollo")
        val arroz = alimentoPlanificadoDePrueba("arroz", cantidadCentesimas = 120)
        val planificados = listOf(pollo, arroz)
        val asignados = planificados.map(AlimentoEnEdicion::de)

        assertEquals(ModalidadDeComida.PLAN_COMPLETO, modalidadDeducida(planificados, asignados))
        assertEquals(
            ModalidadDeComida.EDITADO,
            modalidadDeducida(planificados, listOf(AlimentoEnEdicion(pollo, "180"), asignados[1])),
        )
        assertEquals(ModalidadDeComida.EDITADO, modalidadDeducida(planificados, listOf(asignados[0])))
    }
}
