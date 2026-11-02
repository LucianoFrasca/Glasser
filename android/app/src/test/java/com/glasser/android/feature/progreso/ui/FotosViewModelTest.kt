package com.glasser.android.feature.progreso.ui

import app.cash.turbine.test
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.testutil.FakeProgresoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.fotoDePrueba
import kotlinx.coroutines.CompletableDeferred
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
class FotosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repositorio = FakeProgresoRepository()

    private fun TestScope.crear(): FotosViewModel {
        val viewModel = FotosViewModel(repositorio)
        runCurrent()
        return viewModel
    }

    @Test
    fun `hasta que Room responde no hay lista y despues salen las fotos`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.fotos.value = listOf(fotoDePrueba("f1"), fotoDePrueba("f2"))
        val viewModel = FotosViewModel(repositorio)
        assertNull(viewModel.uiState.value.fotos)

        runCurrent()

        assertEquals(listOf("f1", "f2"), viewModel.uiState.value.fotos?.map { it.id })
    }

    @Test
    fun `descargar una foto la pide una sola vez mientras se baja`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        repositorio.alDescargarFoto = { respuesta.await() }
        val viewModel = crear()

        viewModel.onDescargar("f1")
        runCurrent()
        viewModel.onDescargar("f1")
        runCurrent()

        assertEquals(EstadoDeDescarga.DESCARGANDO, viewModel.uiState.value.descargas["f1"])
        assertEquals(1, repositorio.fotosDescargadas.size)
        respuesta.complete(Result.success(Unit))
        runCurrent()
        assertTrue(viewModel.uiState.value.descargas.isEmpty())
    }

    @Test
    fun `una descarga sin red dice la causa y se puede reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alDescargarFoto = { Result.failure(ErrorDeProgreso.SinConexion()) }
        val viewModel = crear()

        viewModel.onDescargar("f1")
        runCurrent()
        assertEquals(EstadoDeDescarga.SIN_CONEXION, viewModel.uiState.value.descargas["f1"])

        repositorio.alDescargarFoto = { Result.success(Unit) }
        viewModel.onDescargar("f1")
        runCurrent()

        assertEquals(2, repositorio.fotosDescargadas.size)
        assertNull(viewModel.uiState.value.descargas["f1"])
    }

    @Test
    fun `otro error de descarga queda en error`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alDescargarFoto = { Result.failure(ErrorDeProgreso.Inesperado()) }
        val viewModel = crear()

        viewModel.onDescargar("f1")
        runCurrent()

        assertEquals(EstadoDeDescarga.ERROR, viewModel.uiState.value.descargas["f1"])
    }

    @Test
    fun `borrar una foto la pide por su id y avisa`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.fotos.value = listOf(fotoDePrueba("f1"))
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrar("f1")
            runCurrent()

            assertEquals(EventoDeFotos.FotoBorrada, awaitItem())
        }
        assertEquals(listOf("f1"), repositorio.fotosBorradas)
    }

    @Test
    fun `borrar sin conexion avisa y la foto sigue en la lista`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.fotos.value = listOf(fotoDePrueba("f1"))
        repositorio.alBorrarFoto = { Result.failure(ErrorDeProgreso.SinConexion()) }
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrar("f1")
            runCurrent()

            assertEquals(EventoDeFotos.SinConexionParaBorrar, awaitItem())
        }
        assertEquals(listOf("f1"), viewModel.uiState.value.fotos?.map { it.id })
        assertFalse(viewModel.uiState.value.borrando)
    }

    @Test
    fun `otro error al borrar avisa distinto`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alBorrarFoto = { Result.failure(ErrorDeProgreso.NoEncontrado()) }
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrar("f1")
            runCurrent()

            assertEquals(EventoDeFotos.NoSePudoBorrar, awaitItem())
        }
    }

    @Test
    fun `un segundo toque mientras se borra no pide otro borrado`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        repositorio.alBorrarFoto = { respuesta.await() }
        val viewModel = crear()

        viewModel.onBorrar("f1")
        runCurrent()
        assertTrue(viewModel.uiState.value.borrando)
        viewModel.onBorrar("f1")
        runCurrent()
        respuesta.complete(Result.success(Unit))
        runCurrent()

        assertEquals(1, repositorio.fotosBorradas.size)
    }
}
