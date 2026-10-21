package com.glasser.android.feature.alumnos.ui

import app.cash.turbine.test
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetalleAlumnoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeAlumnoRepository()

    private fun crearViewModel(alumnoId: String = "1"): DetalleAlumnoViewModel {
        val alumnoSeleccionado = AlumnoSeleccionadoViewModel()
        alumnoSeleccionado.seleccionar(alumnoId)
        val viewModel = DetalleAlumnoViewModel(repo)
        viewModel.iniciarConAlumnoSeleccionado(alumnoSeleccionado)
        return viewModel
    }

    @Test
    fun `el boton de baja del dialogo nace deshabilitado hasta tildar el check`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo()))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onAbrirDialogoBaja()

        val estado = viewModel.uiState.value
        assertTrue(estado.mostrarDialogoBaja)
        assertFalse(estado.confirmaBaja)
    }

    @Test
    fun `tildar el check habilita el boton del dialogo`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo()))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onAbrirDialogoBaja()
        viewModel.onConfirmaBajaChange(true)

        assertTrue(viewModel.uiState.value.confirmaBaja)
    }

    @Test
    fun `baja exitosa emite evento de volver al listado`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo()))
        repo.alBaja = { Result.success(Unit) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onAbrirDialogoBaja()
            viewModel.onConfirmaBajaChange(true)
            viewModel.onConfirmarBaja()
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is DetalleAlumnoEvento.VolvioAlListado)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `pausar emite snackbar`() = runTest(mainDispatcherRule.dispatcher) {
        val alumno = alumnoActivo()
        repo.ponerAlumnos(listOf(alumno))
        repo.alPausar = { Result.success(alumno.copy(estado = EstadoAlumno.PAUSADO)) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onPausar("Alumno pausado.")
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is DetalleAlumnoEvento.MostrarSnackbar)
            assertEquals("Alumno pausado.", (evento as DetalleAlumnoEvento.MostrarSnackbar).mensaje)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `reactivar emite snackbar`() = runTest(mainDispatcherRule.dispatcher) {
        val alumno = alumnoActivo().copy(estado = EstadoAlumno.PAUSADO)
        repo.ponerAlumnos(listOf(alumno))
        repo.alReactivar = { Result.success(alumno.copy(estado = EstadoAlumno.ACTIVO)) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onReactivar("Alumno reactivado.")
            advanceUntilIdle()

            val evento = awaitItem()
            assertTrue(evento is DetalleAlumnoEvento.MostrarSnackbar)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hay restricciones editadas cuando el valor difiere del guardado`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo(restriccionesSalud = "hombro")))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hayRestriccionesEditadas)

        viewModel.onRestriccionesChange("hombro + rodilla")
        assertTrue(viewModel.uiState.value.hayRestriccionesEditadas)
    }

    @Test
    fun `confirmar baja sin tildar el check no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo()))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onAbrirDialogoBaja()
        viewModel.onConfirmarBaja()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.realizandoBaja)
        assertTrue(viewModel.uiState.value.mostrarDialogoBaja)
    }

    @Test
    fun `sin conexion no oculta el alumno cargado`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo(restriccionesSalud = "hombro")))
        repo.alEditar = { _, _ -> Result.failure(ErrorDeAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onRestriccionesChange("hombro + rodilla")
        viewModel.onGuardar()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertNotNull(estado.alumno)
        assertTrue(estado.sinConexion)
        assertFalse(estado.guardando)
    }
}
