package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.PaginaDeAlimentos
import com.glasser.android.testutil.FakePlanAlimentacionCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.yogurDePrueba
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SelectorAlimentosPlanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val planes = FakePlanAlimentacionCoachRepository()
    private val viewModel = SelectorAlimentosPlanViewModel(planes)

    private val estado get() = viewModel.uiState.value

    private val yogur = yogurDePrueba(id = "a1")
    private val yogurGriego = yogurDePrueba(id = "a2", nombre = "Yogur griego")

    @Test
    fun `sin texto no consulta nada y muestra la instruccion inicial`() = runTest(mainDispatcherRule.dispatcher) {
        advanceUntilIdle()

        assertFalse(estado.hayBusqueda)
        assertTrue(planes.busquedas.isEmpty())
    }

    @Test
    fun `espera 300 ms sin teclear antes de buscar y manda la primera pagina`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogur), pagina, hayMas = true)) }

        viewModel.onTextoChange("yog")
        advanceTimeBy(ANTIRREBOTE_DEL_SELECTOR_MS - 1)
        assertTrue(planes.busquedas.isEmpty())
        assertTrue(estado.buscando)

        advanceTimeBy(2)
        advanceUntilIdle()

        assertEquals(listOf("yog" to 0), planes.busquedas)
        assertEquals(listOf(yogur), estado.resultados)
        assertTrue(estado.hayMas)
        assertFalse(estado.buscando)
    }

    @Test
    fun `cada letra reinicia la espera y solo se busca el ultimo texto`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.onTextoChange("y")
        advanceTimeBy(200)
        viewModel.onTextoChange("yo")
        advanceTimeBy(200)
        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        assertEquals(listOf("yog" to 0), planes.busquedas)
    }

    @Test
    fun `los resultados anteriores se mantienen mientras llegan los nuevos`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogur), pagina, hayMas = false)) }
        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        planes.alBuscar = { _, _ -> awaitCancellation() }
        viewModel.onTextoChange("yogur")
        advanceTimeBy(ANTIRREBOTE_DEL_SELECTOR_MS + 1)

        assertTrue(estado.buscando)
        assertEquals(listOf(yogur), estado.resultados)
    }

    @Test
    fun `vaciar el campo vuelve a la instruccion y no consulta`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogur), pagina, hayMas = false)) }
        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        viewModel.onLimpiar()
        advanceUntilIdle()

        assertEquals(SelectorAlimentosPlanUiState(), estado)
        assertEquals(1, planes.busquedas.size)
    }

    @Test
    fun `sin resultados se explica y no es un error`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.onTextoChange("zzz")
        advanceUntilIdle()

        assertTrue(estado.sinResultados)
        assertNull(estado.error)
    }

    @Test
    fun `sin conexion conserva los resultados y se puede reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogur), pagina, hayMas = false)) }
        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        planes.alBuscar = { _, _ -> Result.failure(ErrorDeAlimento.SinConexion()) }
        viewModel.onTextoChange("yogur")
        advanceUntilIdle()
        assertEquals(ErrorDeBusqueda.SinConexion, estado.error)
        assertEquals(listOf(yogur), estado.resultados)
        assertFalse(estado.sinResultados)

        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogurGriego), pagina, hayMas = false)) }
        viewModel.reintentar()
        advanceUntilIdle()

        assertNull(estado.error)
        assertEquals(listOf(yogurGriego), estado.resultados)
    }

    @Test
    fun `un error del servidor se distingue de la falta de conexion`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, _ -> Result.failure(ErrorDeAlimento.Inesperado()) }

        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        assertEquals(ErrorDeBusqueda.Otro, estado.error)
    }

    @Test
    fun `si no responde en 10 segundos pasa a error`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, _ -> awaitCancellation() }

        viewModel.onTextoChange("yog")
        advanceTimeBy(ANTIRREBOTE_DEL_SELECTOR_MS + TIEMPO_MAXIMO_DE_LA_BUSQUEDA_MS + 1)

        assertEquals(ErrorDeBusqueda.Otro, estado.error)
        assertFalse(estado.buscando)
    }

    @Test
    fun `ver mas suma la pagina siguiente sin repetir alimentos`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina ->
            Result.success(
                if (pagina == 0) PaginaDeAlimentos(listOf(yogur), 0, hayMas = true) else PaginaDeAlimentos(listOf(yogur, yogurGriego), 1, hayMas = false),
            )
        }
        viewModel.onTextoChange("yog")
        advanceUntilIdle()

        viewModel.onVerMas()
        advanceUntilIdle()

        assertEquals(listOf("yog" to 0, "yog" to 1), planes.busquedas)
        assertEquals(listOf(yogur, yogurGriego), estado.resultados)
        assertFalse(estado.hayMas)
        assertFalse(estado.cargandoMas)
    }

    @Test
    fun `reintentar despues de fallar ver mas pide la misma pagina`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogur), pagina, hayMas = true)) }
        viewModel.onTextoChange("yog")
        advanceUntilIdle()
        planes.alBuscar = { _, _ -> Result.failure(ErrorDeAlimento.SinConexion()) }
        viewModel.onVerMas()
        advanceUntilIdle()
        assertEquals(ErrorDeBusqueda.SinConexion, estado.error)

        planes.alBuscar = { _, pagina -> Result.success(PaginaDeAlimentos(listOf(yogurGriego), pagina, hayMas = false)) }
        viewModel.reintentar()
        advanceUntilIdle()

        assertEquals("yog" to 1, planes.busquedas.last())
        assertEquals(listOf(yogur, yogurGriego), estado.resultados)
    }

    @Test
    fun `el texto se recorta a 100 caracteres`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.onTextoChange("a".repeat(150))
        advanceUntilIdle()

        assertEquals(LARGO_MAXIMO_DEL_SELECTOR, estado.texto.length)
    }
}
