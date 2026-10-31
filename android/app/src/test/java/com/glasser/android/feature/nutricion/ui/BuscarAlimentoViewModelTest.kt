package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.testutil.FakeAlimentoRepository
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alimentoDePrueba
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BuscarAlimentoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alimentos = FakeAlimentoRepository()
    private val conectividad = FakeConectividad()

    private val banana = alimentoDePrueba("banana", "Banana")
    private val bananita = alimentoDePrueba("bananita", "Bananita light")

    private fun TestScope.crear(): BuscarAlimentoViewModel {
        val viewModel = BuscarAlimentoViewModel(alimentos, conectividad)
        runCurrent()
        return viewModel
    }

    @Test
    fun `sin texto muestra de tu plan y usados antes`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.deTuPlan.value = listOf(banana)
        alimentos.usadosAntes.value = listOf(bananita)
        val viewModel = crear()

        val estado = viewModel.uiState.value
        assertEquals(listOf(banana), estado.deTuPlan)
        assertEquals(listOf(bananita), estado.usadosAntes)
        assertFalse(estado.buscando)
        assertFalse(estado.sinSugerencias)
    }

    @Test
    fun `lo local aparece al instante y la red espera el antirrebote`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.guardados.value = listOf(banana)
        val viewModel = crear()

        viewModel.onTextoChange("ban")
        runCurrent()

        assertEquals(listOf(banana), viewModel.uiState.value.resultados)
        assertTrue(viewModel.uiState.value.buscandoEnLinea)
        assertTrue(alimentos.busquedasEnLinea.isEmpty())

        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS - 1)
        runCurrent()
        assertTrue(alimentos.busquedasEnLinea.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("ban" to 0), alimentos.busquedasEnLinea)
        assertFalse(viewModel.uiState.value.buscandoEnLinea)
    }

    @Test
    fun `seguir escribiendo reinicia la espera y consulta una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()

        viewModel.onTextoChange("ba")
        advanceTimeBy(200)
        viewModel.onTextoChange("ban")
        advanceTimeBy(200)
        runCurrent()
        assertTrue(alimentos.busquedasEnLinea.isEmpty())

        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf("ban" to 0), alimentos.busquedasEnLinea)
    }

    @Test
    fun `con una sola letra no busca`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()

        viewModel.onTextoChange("b")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS * 2)
        runCurrent()

        assertTrue(alimentos.busquedasEnLinea.isEmpty())
        assertFalse(viewModel.uiState.value.buscando)
        assertFalse(viewModel.uiState.value.buscandoEnLinea)
    }

    @Test
    fun `la busqueda en linea que pasa de 5 segundos corta con un aviso y deja lo local`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.guardados.value = listOf(banana)
        alimentos.alBuscarEnLinea = { _, _ ->
            delay(60_000)
            Result.success(PaginaEnLinea(0, false))
        }
        val viewModel = crear()

        viewModel.onTextoChange("ban")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS + TOPE_DE_LA_BUSQUEDA_EN_LINEA_MS - 1)
        runCurrent()
        assertTrue(viewModel.uiState.value.buscandoEnLinea)

        advanceTimeBy(1)
        runCurrent()
        val estado = viewModel.uiState.value
        assertFalse(estado.buscandoEnLinea)
        assertTrue(estado.errorEnLinea)
        assertEquals(listOf(banana), estado.resultados)
    }

    @Test
    fun `sin conexion lo avisa al instante y no consulta la red`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        alimentos.guardados.value = listOf(banana)
        val viewModel = crear()
        assertTrue(viewModel.uiState.value.sinConexion)

        viewModel.onTextoChange("ban")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS * 2)
        runCurrent()

        assertTrue(alimentos.busquedasEnLinea.isEmpty())
        assertEquals(listOf(banana), viewModel.uiState.value.resultados)
        assertFalse(viewModel.uiState.value.errorEnLinea)
    }

    @Test
    fun `si la red falla por falta de conexion no es un error del servidor`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarEnLinea = { _, _ -> Result.failure(ErrorDeAlimento.SinConexion()) }
        val viewModel = crear()

        viewModel.onTextoChange("ban")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS)
        runCurrent()

        assertTrue(viewModel.uiState.value.sinConexion)
        assertFalse(viewModel.uiState.value.errorEnLinea)
    }

    @Test
    fun `un error del servidor muestra el aviso`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarEnLinea = { _, _ -> Result.failure(ErrorDeAlimento.Inesperado()) }
        val viewModel = crear()

        viewModel.onTextoChange("ban")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS)
        runCurrent()

        assertTrue(viewModel.uiState.value.errorEnLinea)
    }

    @Test
    fun `ver mas trae la pagina siguiente`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarEnLinea = { _, pagina -> Result.success(PaginaEnLinea(pagina, hayMas = pagina < 1)) }
        val viewModel = crear()

        viewModel.onTextoChange("ban")
        advanceTimeBy(ANTIRREBOTE_DE_LA_BUSQUEDA_MS)
        runCurrent()
        assertTrue(viewModel.uiState.value.hayMas)

        viewModel.onVerMas()
        runCurrent()

        assertEquals(listOf("ban" to 0, "ban" to 1), alimentos.busquedasEnLinea)
        assertFalse(viewModel.uiState.value.hayMas)
        assertFalse(viewModel.uiState.value.cargandoMas)
    }

    @Test
    fun `limpiar vuelve a las sugerencias`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.onTextoChange("ban")

        viewModel.onLimpiar()
        runCurrent()

        assertEquals("", viewModel.uiState.value.texto)
        assertFalse(viewModel.uiState.value.buscando)
        assertTrue(viewModel.uiState.value.resultados.isEmpty())
    }
}
