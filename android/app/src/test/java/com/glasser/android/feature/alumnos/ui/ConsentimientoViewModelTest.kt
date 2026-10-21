package com.glasser.android.feature.alumnos.ui

import app.cash.turbine.test
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alumnoActivo
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
    fun `si consentimientoEn no es null auto navega sin mostrar la pantalla`() = runTest(mainDispatcherRule.dispatcher) {
        val alumnoConConsentimiento = alumnoActivo().copy(consentimientoEn = Instant.now())
        repo.ponerAlumnoActual(alumnoConConsentimiento)

        val viewModel = crearViewModel()

        viewModel.eventos.test {
            advanceUntilIdle()
            val evento = awaitItem()
            assertTrue(evento is ConsentimientoEvento.NavegaAHoy)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `si consentimientoEn es null muestra la pantalla normal`() = runTest(mainDispatcherRule.dispatcher) {
        val alumnoPendiente = alumnoActivo().copy(consentimientoEn = null)
        repo.ponerAlumnoActual(alumnoPendiente)

        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.cargando)
    }

    @Test
    fun `aceptar offline navega aunque la red falle`() = runTest(mainDispatcherRule.dispatcher) {
        val alumnoPendiente = alumnoActivo().copy(consentimientoEn = null)
        repo.ponerAlumnoActual(alumnoPendiente)

        val viewModel = crearViewModel()
        advanceUntilIdle()

        // La red falla, pero Room escribe local primero
        repo.alAceptarConsentimiento = {
            // Simula que Room actualizó el alumno con el consentimiento
            repo.ponerAlumnoActual(alumnoPendiente.copy(consentimientoEn = Instant.now()))
            Result.failure(ErrorDeAlumno.SinConexion())
        }

        viewModel.eventos.test {
            viewModel.onAceptar()
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is ConsentimientoEvento.NavegaAHoy)
            cancelAndIgnoreRemainingEvents()
        }

        // No hay error visible porque es SinConexion (offline first)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `cerrar sesion llama a logout y emite evento`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnoActual(alumnoActivo().copy(consentimientoEn = null))

        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onCerrarSesion()
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is ConsentimientoEvento.CerroSesion)
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(sesionRepo.llamadasLogout > 0)
    }

    @Test
    fun `error inesperado de red muestra el banner de error`() = runTest(mainDispatcherRule.dispatcher) {
        val alumnoPendiente = alumnoActivo().copy(consentimientoEn = null)
        repo.ponerAlumnoActual(alumnoPendiente)

        val viewModel = crearViewModel()
        advanceUntilIdle()

        repo.alAceptarConsentimiento = { Result.failure(ErrorDeAlumno.Inesperado()) }
        viewModel.onAceptar()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.error is ErrorDeAlumno.Inesperado)
    }
}
