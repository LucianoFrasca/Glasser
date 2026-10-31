package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.ErrorDeCargaDeAlimento
import com.glasser.android.navigation.ARGUMENTO_CODIGO_DE_BARRAS
import com.glasser.android.testutil.FakeAlimentoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alimentoDePrueba
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CargarAlimentoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alimentos = FakeAlimentoRepository()

    private fun TestScope.crear(codigo: String? = null): CargarAlimentoViewModel {
        val argumentos = if (codigo == null) emptyMap() else mapOf(ARGUMENTO_CODIGO_DE_BARRAS to codigo)
        val viewModel = CargarAlimentoViewModel(SavedStateHandle(argumentos), alimentos)
        runCurrent()
        return viewModel
    }

    private fun CargarAlimentoViewModel.completar(grasas: String = "0") {
        onCampoChange(CampoDeAlimento.NOMBRE, "Galletitas")
        onCampoChange(CampoDeAlimento.KCAL, "450")
        onCampoChange(CampoDeAlimento.PROTEINAS, "8,5")
        onCampoChange(CampoDeAlimento.CARBOHIDRATOS, "70")
        onCampoChange(CampoDeAlimento.GRASAS, grasas)
    }

    @Test
    fun `el codigo que vino del escaner llega completado`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear("7790040123456")

        assertEquals("7790040123456", viewModel.uiState.value.formulario.codigo)
        assertFalse(viewModel.uiState.value.hayCambios)
    }

    @Test
    fun `solo se puede guardar con nombre y los cuatro valores y un campo vacio no es cero`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        assertFalse(viewModel.uiState.value.puedeGuardar)

        viewModel.completar(grasas = "")
        assertFalse(viewModel.uiState.value.puedeGuardar)

        viewModel.onCampoChange(CampoDeAlimento.GRASAS, "0")
        assertTrue(viewModel.uiState.value.puedeGuardar)
    }

    @Test
    fun `con un valor fuera de rango no guarda y manda el foco al primer error`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.completar()
        viewModel.onCampoChange(CampoDeAlimento.PROTEINAS, "10000,01")
        viewModel.onCampoChange(CampoDeAlimento.GRASAS, "99999")

        viewModel.foco.test {
            viewModel.onGuardar()
            assertEquals(CampoDeAlimento.PROTEINAS, awaitItem())
        }
        assertTrue(alimentos.creados.isEmpty())
        assertEquals(ErrorDeCampo.VALOR_INVALIDO, viewModel.uiState.value.errorVisible(CampoDeAlimento.PROTEINAS))
    }

    @Test
    fun `un error de un campo solo se ve despues de dejarlo o de intentar guardar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.onCampoChange(CampoDeAlimento.CODIGO, "123")
        assertNull(viewModel.uiState.value.errorVisible(CampoDeAlimento.CODIGO))

        viewModel.onCampoSalio(CampoDeAlimento.CODIGO)

        assertEquals(ErrorDeCampo.CODIGO_INVALIDO, viewModel.uiState.value.errorVisible(CampoDeAlimento.CODIGO))
    }

    @Test
    fun `guardar manda los valores por 100 g y entrega el alimento creado`() = runTest(mainDispatcherRule.dispatcher) {
        val creado = alimentoDePrueba("nuevo", "Galletitas")
        alimentos.alCrear = { Result.success(creado) }
        val viewModel = crear()
        viewModel.completar()

        viewModel.cargado.test {
            viewModel.onGuardar()
            runCurrent()
            assertEquals(AlimentoCargado(creado, OrigenDelAlimento.CARGADO_A_MANO), awaitItem())
        }
        with(alimentos.creados.single()) {
            assertEquals(45_000L, macrosPor100Gramos.kcalCentesimas)
            assertEquals(850L, macrosPor100Gramos.proteinasCentesimas)
            assertEquals(0L, macrosPor100Gramos.grasasCentesimas)
        }
    }

    @Test
    fun `sin conexion conserva todo lo escrito y vuelve a habilitar el boton`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alCrear = { Result.failure(ErrorDeCargaDeAlimento.SinConexion()) }
        val viewModel = crear()
        viewModel.completar()

        viewModel.onGuardar()
        runCurrent()

        val estado = viewModel.uiState.value
        assertTrue(estado.sinConexion)
        assertFalse(estado.guardando)
        assertTrue(estado.puedeGuardar)
        assertEquals("Galletitas", estado.formulario.nombre)
    }

    @Test
    fun `un error del servidor conserva todo`() = runTest(mainDispatcherRule.dispatcher) {
        alimentos.alCrear = { Result.failure(ErrorDeCargaDeAlimento.Inesperado()) }
        val viewModel = crear()
        viewModel.completar()

        viewModel.onGuardar()
        runCurrent()

        assertTrue(viewModel.uiState.value.errorAlGuardar)
        assertEquals("450", viewModel.uiState.value.formulario.kcal)
    }

    @Test
    fun `un codigo ya cargado ofrece usar el que ya existe`() = runTest(mainDispatcherRule.dispatcher) {
        val existente = alimentoDePrueba("viejo", "Galletitas", codigo = "7790040123456")
        alimentos.alCrear = { Result.failure(ErrorDeCargaDeAlimento.CodigoYaCargado()) }
        alimentos.alBuscarPorCodigo = { Result.success(existente) }
        val viewModel = crear("7790040123456")
        viewModel.completar()

        viewModel.onGuardar()
        runCurrent()
        assertTrue(viewModel.uiState.value.codigoYaCargado)

        viewModel.cargado.test {
            viewModel.onUsarElQueYaCargaste()
            runCurrent()
            assertEquals(AlimentoCargado(existente, OrigenDelAlimento.ENCONTRADO), awaitItem())
        }
    }

    @Test
    fun `volver con datos escritos pide confirmacion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        assertFalse(viewModel.uiState.value.hayCambios)

        viewModel.onCampoChange(CampoDeAlimento.NOMBRE, "G")
        assertTrue(viewModel.uiState.value.hayCambios)
        viewModel.onPedirSalida()
        assertTrue(viewModel.uiState.value.confirmandoSalida)
        viewModel.onSeguirEditando()
        assertFalse(viewModel.uiState.value.confirmandoSalida)
    }
}
