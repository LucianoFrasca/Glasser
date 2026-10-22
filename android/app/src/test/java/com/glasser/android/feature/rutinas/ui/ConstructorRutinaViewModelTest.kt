package com.glasser.android.feature.rutinas.ui

import app.cash.turbine.test
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.REMO
import com.glasser.android.testutil.alumnoActivo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConstructorRutinaViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alumnos = FakeAlumnoRepository()
    private val viewModel = ConstructorRutinaViewModel(alumnos)

    private val estado get() = viewModel.uiState.value
    private val nombresDeDias get() = estado.borrador.dias.map { it.nombre }

    /** Agrega un día y le suma los [ejercicios] con los parámetros por defecto. */
    private fun diaConEjercicios(vararg ejercicios: Ejercicio) {
        viewModel.agregarDia()
        ejercicios.forEach {
            viewModel.elegirEjercicio(it)
            viewModel.confirmarFormulario()
        }
    }

    @Test
    fun `arranca sin dias ni cambios`() {
        assertTrue(estado.borrador.dias.isEmpty())
        assertFalse(estado.hayCambios)
        assertNull(estado.diaActual)
    }

    @Test
    fun `iniciar muestra el nombre del alumno`() = runTest(mainDispatcherRule.dispatcher) {
        alumnos.ponerAlumnos(listOf(alumnoActivo(id = "a1", nombre = "Tomás Medina")))

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals("Tomás Medina", estado.nombreAlumno)
    }

    @Test
    fun `agregar un dia crea Dia N, lo abre y hay cambios`() {
        assertTrue(viewModel.agregarDia())
        assertTrue(viewModel.agregarDia())

        assertEquals(listOf("Día 1", "Día 2"), nombresDeDias)
        assertEquals(1, estado.diaActual)
        assertTrue(estado.hayCambios)
    }

    @Test
    fun `no deja pasar de 7 dias`() {
        repeat(LimitesRutina.DIAS.last) { assertTrue(viewModel.agregarDia()) }

        assertFalse(estado.puedeAgregarDia)
        assertFalse(viewModel.agregarDia())
        assertEquals(LimitesRutina.DIAS.last, estado.borrador.dias.size)
    }

    @Test
    fun `el nombre por defecto elige un numero libre despues de quitar un dia`() {
        repeat(3) { viewModel.agregarDia() }
        viewModel.quitarDia(0)

        viewModel.agregarDia()

        assertEquals(listOf("Día 2", "Día 3", "Día 1"), nombresDeDias)
    }

    @Test
    fun `mover un dia lo intercambia con su vecino y respeta los bordes`() {
        repeat(3) { viewModel.agregarDia() }

        assertTrue(viewModel.moverDia(2, -1))
        assertEquals(listOf("Día 1", "Día 3", "Día 2"), nombresDeDias)
        assertTrue(viewModel.moverDia(0, 1))
        assertEquals(listOf("Día 3", "Día 1", "Día 2"), nombresDeDias)
        assertFalse(viewModel.moverDia(0, -1))
        assertFalse(viewModel.moverDia(2, 1))
        assertEquals(listOf("Día 3", "Día 1", "Día 2"), nombresDeDias)
    }

    @Test
    fun `quitar un dia sin ejercicios es inmediato, avisa y se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        repeat(2) { viewModel.agregarDia() }

        viewModel.eventos.test {
            viewModel.quitarDia(0)

            assertEquals(RutinaEvento.DiaQuitado, awaitItem())
            assertEquals(listOf("Día 2"), nombresDeDias)
            assertNull(estado.diaPorQuitar)

            viewModel.deshacerQuitar()
            assertEquals(listOf("Día 1", "Día 2"), nombresDeDias)
        }
    }

    @Test
    fun `quitar un dia con ejercicios pide confirmacion antes de quitarlo`() {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.quitarDia(0)
        assertEquals(0, estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.cancelarQuitarDia()
        assertNull(estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.quitarDia(0)
        viewModel.confirmarQuitarDia()
        assertTrue(estado.borrador.dias.isEmpty())
        assertNull(estado.diaPorQuitar)
    }

    @Test
    fun `deshacer deja de valer despues de otro cambio`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.quitarDia(0)

        viewModel.agregarDia()
        viewModel.deshacerQuitar()

        assertEquals(listOf("Día 2", "Día 1"), nombresDeDias)
    }

    @Test
    fun `abrir un dia deja su nombre en el campo salvo que sea el de por defecto`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(1)
        viewModel.onNombreDiaChange("Espalda")

        viewModel.abrirDia(0)
        assertEquals("", estado.nombreDiaTexto)
        viewModel.abrirDia(1)
        assertEquals("Espalda", estado.nombreDiaTexto)
    }

    @Test
    fun `tipear el nombre lo guarda en el dia y vaciarlo vuelve al nombre por defecto`() {
        viewModel.agregarDia()
        viewModel.onNombreDiaChange("Pecho y tríceps")
        assertEquals("Pecho y tríceps", nombresDeDias.single())

        viewModel.onNombreDiaChange("   ")

        assertEquals("Día 1", nombresDeDias.single())
        assertFalse(estado.nombreDiaRepetido)
    }

    @Test
    fun `detecta el nombre repetido y el demasiado largo`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(0)
        viewModel.onNombreDiaChange("piernas")
        viewModel.abrirDia(1)

        viewModel.onNombreDiaChange("Piernas")
        assertTrue(estado.nombreDiaRepetido)
        assertEquals(listOf(1), estado.diasConNombreInvalido)

        viewModel.onNombreDiaChange("x".repeat(LimitesRutina.NOMBRE_DIA_MAXIMO + 1))
        assertFalse(estado.nombreDiaRepetido)
        assertTrue(estado.nombreDiaDemasiadoLargo)
        assertEquals(listOf(1), estado.diasConNombreInvalido)
    }

    @Test
    fun `agregar un ejercicio con los valores por defecto lo suma al dia y cierra el formulario`() {
        viewModel.agregarDia()

        assertTrue(viewModel.elegirEjercicio(PRESS_BANCA))
        assertEquals(PRESS_BANCA, estado.formulario?.ejercicio)
        assertTrue(viewModel.confirmarFormulario())

        val ejercicio = estado.dia?.ejercicios?.single()
        assertEquals(PRESS_BANCA, ejercicio?.ejercicio)
        assertEquals(LimitesRutina.SERIES_INICIAL, ejercicio?.series)
        assertNull(ejercicio?.cargaSugeridaKg)
        assertNull(estado.formulario)
    }

    @Test
    fun `los parametros del formulario llegan al ejercicio`() {
        viewModel.agregarDia()
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.onSeriesChange(4)
        viewModel.onRepeticionesChange(8)
        viewModel.onDescansoChange(150)
        viewModel.onCargaChange("62,5")
        viewModel.onPideRirChange(true)

        viewModel.confirmarFormulario()

        val ejercicio = estado.dia?.ejercicios?.single()
        assertEquals(4, ejercicio?.series)
        assertEquals(8, ejercicio?.repeticiones)
        assertEquals(150, ejercicio?.descansoSegundos)
        assertEquals(62.5, ejercicio?.cargaSugeridaKg)
        assertEquals(true, ejercicio?.pideRir)
    }

    @Test
    fun `con la carga invalida no se confirma el formulario`() {
        viewModel.agregarDia()
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.onCargaChange("700")

        assertFalse(viewModel.confirmarFormulario())

        assertTrue(estado.dia?.ejercicios?.isEmpty() == true)
        assertEquals(PRESS_BANCA, estado.formulario?.ejercicio)
    }

    @Test
    fun `no deja elegir un ejercicio que ya esta en el dia`() {
        diaConEjercicios(PRESS_BANCA)

        assertFalse(viewModel.elegirEjercicio(PRESS_BANCA))

        assertNull(estado.formulario)
    }

    @Test
    fun `no deja pasar de 15 ejercicios por dia`() {
        viewModel.agregarDia()
        val grupo = GrupoMuscular("g", "Pecho")
        repeat(LimitesRutina.EJERCICIOS_POR_DIA.last) {
            assertTrue(viewModel.elegirEjercicio(Ejercicio("e$it", "Ejercicio $it", grupo)))
            assertTrue(viewModel.confirmarFormulario())
        }

        assertFalse(estado.puedeAgregarEjercicio)
        assertFalse(viewModel.elegirEjercicio(PRESS_BANCA))
    }

    @Test
    fun `editar un ejercicio precarga el formulario y guardar lo reemplaza en su lugar`() {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.editarEjercicio(0)
        assertTrue(estado.formulario?.esEdicion == true)
        viewModel.onSeriesChange(5)
        assertTrue(viewModel.confirmarFormulario())

        val ejercicios = estado.dia?.ejercicios.orEmpty()
        assertEquals(listOf(PRESS_BANCA, REMO), ejercicios.map { it.ejercicio })
        assertEquals(5, ejercicios[0].series)
        assertEquals(LimitesRutina.SERIES_INICIAL, ejercicios[1].series)
    }

    @Test
    fun `mover un ejercicio lo intercambia con su vecino`() {
        diaConEjercicios(PRESS_BANCA, REMO, APERTURAS)

        assertTrue(viewModel.moverEjercicio(2, -1))
        assertEquals(listOf(PRESS_BANCA, APERTURAS, REMO), estado.dia?.ejercicios?.map { it.ejercicio })
        assertFalse(viewModel.moverEjercicio(0, -1))
        assertFalse(viewModel.moverEjercicio(2, 1))
    }

    @Test
    fun `quitar un ejercicio avisa y se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.eventos.test {
            viewModel.quitarEjercicio(0)

            assertEquals(RutinaEvento.EjercicioQuitado, awaitItem())
            assertEquals(listOf(REMO), estado.dia?.ejercicios?.map { it.ejercicio })

            viewModel.deshacerQuitar()
            assertEquals(listOf(PRESS_BANCA, REMO), estado.dia?.ejercicios?.map { it.ejercicio })
        }
    }

    @Test
    fun `los problemas se muestran recien al salir de un dia y marcan los dias vacios`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(0)
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.confirmarFormulario()
        assertFalse(estado.validacionVisible)

        viewModel.cerrarDia()

        assertTrue(estado.validacionVisible)
        assertEquals(listOf(1), estado.diasSinEjercicios)
        assertEquals(1, estado.cantidadDeEjercicios)
    }
}
