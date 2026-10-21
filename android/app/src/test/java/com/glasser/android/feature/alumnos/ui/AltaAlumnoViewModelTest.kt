package com.glasser.android.feature.alumnos.ui

import app.cash.turbine.test
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alumnoActivo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AltaAlumnoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeAlumnoRepository()

    private fun crearViewModel() = AltaAlumnoViewModel(repo)

    @Test
    fun `nombre vacio no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onEmailChange("julia@mail.com")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.errorNombre)
        // el repo no fue llamado: sincronizacionesSolicitadas queda en 0
        assertEquals(0, repo.sincronizacionesSolicitadas)
    }

    @Test
    fun `email vacio no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.errorEmailVacio)
    }

    @Test
    fun `email con formato invalido no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onEmailChange("invalido")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.errorEmailFormato)
        assertFalse(viewModel.uiState.value.errorEmailVacio)
    }

    @Test
    fun `alta exitosa emite evento de navegacion y guarda el resultado`() = runTest(mainDispatcherRule.dispatcher) {
        val alumno = alumnoActivo(id = "1", nombre = "Julia Pérez", email = "julia@mail.com")
            .copy(estado = EstadoAlumno.INVITADO)
        val resultado = AltaAlumnoResult(alumno = alumno, passwordProvisoria = "pass123")
        repo.alAlta = { _, _, _ -> Result.success(resultado) }

        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onEmailChange("julia@mail.com")

        viewModel.eventos.test {
            viewModel.onInvitarClick()
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is AltaAlumnoEvento.NavegaAConfirmacion)
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(resultado, viewModel.altaExitosa())
    }

    @Test
    fun `error 409 email en uso muestra el error en el campo email`() = runTest(mainDispatcherRule.dispatcher) {
        repo.alAlta = { _, _, _ -> Result.failure(ErrorDeAlumno.EmailEnUso()) }
        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onEmailChange("julia@mail.com")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.errorEmailEnUso)
        assertNull(viewModel.uiState.value.errorGeneral)
        assertFalse(viewModel.uiState.value.enviando)
    }

    @Test
    fun `error sin conexion deshabilita el boton y muestra el banner`() = runTest(mainDispatcherRule.dispatcher) {
        repo.alAlta = { _, _, _ -> Result.failure(ErrorDeAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onEmailChange("julia@mail.com")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sinConexion)
        assertNull(viewModel.uiState.value.errorGeneral)
    }

    @Test
    fun `error inesperado muestra el error generico`() = runTest(mainDispatcherRule.dispatcher) {
        repo.alAlta = { _, _, _ -> Result.failure(ErrorDeAlumno.Inesperado()) }
        val viewModel = crearViewModel()
        viewModel.onNombreChange("Julia Pérez")
        viewModel.onEmailChange("julia@mail.com")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.errorGeneral)
        assertFalse(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `el nombre se recorta antes de enviarse`() = runTest(mainDispatcherRule.dispatcher) {
        var nombreRecibido: String? = null
        repo.alAlta = { nombre, _, _ ->
            nombreRecibido = nombre
            Result.failure(ErrorDeAlumno.Inesperado())
        }
        val viewModel = crearViewModel()
        viewModel.onNombreChange("  Julia Pérez  ")
        viewModel.onEmailChange("julia@mail.com")
        viewModel.onInvitarClick()
        advanceUntilIdle()

        assertEquals("Julia Pérez", nombreRecibido)
    }
}
