package com.glasser.android.feature.alumnos.ui

import app.cash.turbine.test
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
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
class ConsentimientoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeAlumnoRepository()
    private val sesionRepo = FakeSesionRepository()

    private fun crearViewModel() = ConsentimientoViewModel(repo, sesionRepo)

    @Test
    fun `al reabrir con el consentimiento ya aceptado navega a Hoy sin mostrar la pantalla`() =
        runTest(mainDispatcherRule.dispatcher) {
            repo.ponerConsentimientoAceptado(true)

            val viewModel = crearViewModel()

            viewModel.eventos.test {
                advanceUntilIdle()
                assertEquals(ConsentimientoEvento.NavegaAHoy, awaitItem())
                expectNoEvents()
            }
            assertTrue(viewModel.uiState.value.cargando)
        }

    @Test
    fun `sin consentimiento muestra la pantalla y no navega`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.eventos.test {
            advanceUntilIdle()
            expectNoEvents()
        }
        assertFalse(viewModel.uiState.value.cargando)
    }

    @Test
    fun `aceptar navega a Hoy una sola vez en cuanto se guarda la marca local`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()

            viewModel.eventos.test {
                viewModel.onAceptar()
                advanceUntilIdle()

                assertEquals(ConsentimientoEvento.NavegaAHoy, awaitItem())
                // Otra emisión de Room no vuelve a navegar.
                repo.ponerConsentimientoAceptado(false)
                repo.ponerConsentimientoAceptado(true)
                advanceUntilIdle()
                expectNoEvents()
            }
            assertFalse(viewModel.uiState.value.aceptando)
            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `aceptar no espera a la red, la navegacion sale solo de la marca local`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()
            // El repositorio tuvo éxito pero la marca todavía no llegó: no se navega por el resultado.
            repo.alAceptarConsentimiento = { Result.success(Unit) }

            viewModel.eventos.test {
                viewModel.onAceptar()
                advanceUntilIdle()
                expectNoEvents()

                repo.ponerConsentimientoAceptado(true)
                advanceUntilIdle()
                assertEquals(ConsentimientoEvento.NavegaAHoy, awaitItem())
            }
        }

    @Test
    fun `cerrar sesion llama a logout y emite evento`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onCerrarSesion()
            advanceUntilIdle()

            assertEquals(ConsentimientoEvento.CerroSesion, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(sesionRepo.llamadasLogout > 0)
    }

    @Test
    fun `si aceptar falla muestra el error y no navega`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        repo.alAceptarConsentimiento = { Result.failure(ErrorDeAlumno.Inesperado()) }

        viewModel.eventos.test {
            viewModel.onAceptar()
            advanceUntilIdle()
            expectNoEvents()
        }

        assertTrue(viewModel.uiState.value.error is ErrorDeAlumno.Inesperado)
        assertFalse(viewModel.uiState.value.aceptando)
    }
}
