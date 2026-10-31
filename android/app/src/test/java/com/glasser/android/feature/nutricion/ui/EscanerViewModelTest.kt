package com.glasser.android.feature.nutricion.ui

import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.testutil.FakeAlimentoRepository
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
class EscanerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alimentos = FakeAlimentoRepository()
    private val codigo = "7790040123456"

    private fun TestScope.crear(): EscanerViewModel {
        val viewModel = EscanerViewModel(alimentos)
        runCurrent()
        return viewModel
    }

    @Test
    fun `un codigo conocido entrega el alimento`() = runTest(mainDispatcherRule.dispatcher) {
        val banana = alimentoDePrueba("banana", codigo = codigo)
        alimentos.alBuscarPorCodigo = { Result.success(banana) }
        val viewModel = crear()

        viewModel.encontrado.test {
            viewModel.onCodigoLeido(codigo)
            runCurrent()
            assertEquals(banana, awaitItem())
        }
    }

    @Test
    fun `un codigo desconocido ofrece la carga manual con el codigo`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = { Result.failure(ErrorDeAlimento.NoEncontrado()) }
        val viewModel = crear()

        viewModel.onCodigoLeido(codigo)
        runCurrent()

        assertEquals(EtapaDelEscaneo.Desconocido(codigo), viewModel.uiState.value.etapa)
    }

    @Test
    fun `sin conexion y un codigo nuevo avisa al instante`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = { Result.failure(ErrorDeAlimento.SinConexion()) }
        val viewModel = crear()

        viewModel.onCodigoLeido(codigo)
        runCurrent()

        assertEquals(EtapaDelEscaneo.SinConexion(codigo), viewModel.uiState.value.etapa)
    }

    @Test
    fun `un error del servidor no afirma que el codigo no exista`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = { Result.failure(ErrorDeAlimento.Inesperado()) }
        val viewModel = crear()

        viewModel.onCodigoLeido(codigo)
        runCurrent()

        assertEquals(EtapaDelEscaneo.ErrorDeBusqueda(codigo), viewModel.uiState.value.etapa)
    }

    @Test
    fun `pasados 5 segundos sale con la carga manual`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = {
            delay(60_000)
            Result.failure(ErrorDeAlimento.Inesperado())
        }
        val viewModel = crear()

        viewModel.onCodigoLeido(codigo)
        advanceTimeBy(TOPE_DE_LA_BUSQUEDA_POR_CODIGO_MS - 1)
        runCurrent()
        assertEquals(EtapaDelEscaneo.Buscando, viewModel.uiState.value.etapa)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(EtapaDelEscaneo.ErrorDeBusqueda(codigo), viewModel.uiState.value.etapa)
    }

    @Test
    fun `mientras busca ignora las demas lecturas y un formato invalido`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = {
            delay(1_000)
            Result.failure(ErrorDeAlimento.NoEncontrado())
        }
        val viewModel = crear()

        viewModel.onCodigoLeido("123")
        runCurrent()
        assertTrue(alimentos.codigosPedidos.isEmpty())

        viewModel.onCodigoLeido(codigo)
        viewModel.onCodigoLeido("7791234567895")
        runCurrent()

        assertEquals(listOf(codigo), alimentos.codigosPedidos)
    }

    @Test
    fun `cancelar vuelve a apuntar`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = {
            delay(60_000)
            Result.failure(ErrorDeAlimento.Inesperado())
        }
        val viewModel = crear()
        viewModel.onCodigoLeido(codigo)
        runCurrent()

        viewModel.onCancelar()
        advanceTimeBy(TOPE_DE_LA_BUSQUEDA_POR_CODIGO_MS * 2)
        runCurrent()

        assertEquals(EtapaDelEscaneo.Apuntando, viewModel.uiState.value.etapa)
    }

    @Test
    fun `sin leer nada en 4 segundos sugiere la linterna`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        assertFalse(viewModel.uiState.value.pocaLuz)

        advanceTimeBy(ESPERA_POR_POCA_LUZ_MS)
        runCurrent()

        assertTrue(viewModel.uiState.value.pocaLuz)
    }

    @Test
    fun `el codigo escrito se valida antes de consultar`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alBuscarPorCodigo = { Result.failure(ErrorDeAlimento.NoEncontrado()) }
        val viewModel = crear()
        viewModel.onEscribirCodigo()

        viewModel.onCodigoEscritoChange("12ab3")
        assertEquals("123", viewModel.uiState.value.codigoEscrito)
        viewModel.onBuscarCodigoEscrito()
        runCurrent()
        assertTrue(viewModel.uiState.value.codigoEscritoInvalido)
        assertTrue(alimentos.codigosPedidos.isEmpty())

        viewModel.onCodigoEscritoChange(codigo)
        viewModel.onBuscarCodigoEscrito()
        runCurrent()
        assertEquals(listOf(codigo), alimentos.codigosPedidos)
        assertFalse(viewModel.uiState.value.escribiendoCodigo)
    }
}
