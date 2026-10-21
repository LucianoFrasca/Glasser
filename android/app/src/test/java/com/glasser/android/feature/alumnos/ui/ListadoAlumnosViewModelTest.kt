package com.glasser.android.feature.alumnos.ui

import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.MainDispatcherRule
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
class ListadoAlumnosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeAlumnoRepository()

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado
    private fun crearViewModel() = ListadoAlumnosViewModel(repo)

    @Test
    fun `estado inicial esta cargando`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        assertTrue(viewModel.uiState.value.cargando)
    }

    @Test
    fun `cuando Room emite la lista pasa a contenido y cargando se apaga`() = runTest(mainDispatcherRule.dispatcher) {
        val alumnos = listOf(alumnoActivo())
        repo.ponerAlumnos(alumnos)

        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertFalse(estado.cargando)
        assertEquals(alumnos, estado.lista)
    }

    @Test
    fun `filtro por nombre busca por nombre y email en el cliente sin red`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(
            alumnoActivo(id = "1", nombre = "Tomás Medina", email = "tomas@mail.com"),
            alumnoActivo(id = "2", nombre = "Julia Pérez", email = "julia@mail.com"),
        ))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onBusquedaChange("julia")
        advanceUntilIdle()

        val filtrada = viewModel.uiState.value.listaFiltrada
        assertEquals(1, filtrada.size)
        assertEquals("Julia Pérez", filtrada.first().nombre)
    }

    @Test
    fun `filtro por email funciona igual que por nombre`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(
            alumnoActivo(id = "1", nombre = "Tomás Medina", email = "tomas@mail.com"),
            alumnoActivo(id = "2", nombre = "Julia Pérez", email = "julia@mail.com"),
        ))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onBusquedaChange("tomas@")
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.listaFiltrada.size)
        assertEquals("Tomás Medina", viewModel.uiState.value.listaFiltrada.first().nombre)
    }

    @Test
    fun `filtro por estado filtra solo los de ese estado`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(
            alumnoActivo(id = "1"),
            alumnoActivo(id = "2").copy(estado = EstadoAlumno.INVITADO),
        ))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onFiltroEstadoChange(EstadoAlumno.ACTIVO)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.listaFiltrada.size)
        assertEquals(EstadoAlumno.ACTIVO, viewModel.uiState.value.listaFiltrada.first().estado)
    }

    @Test
    fun `error de sincronizacion no oculta los datos ya en Room`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerAlumnos(listOf(alumnoActivo()))
        repo.alSincronizar = { Result.failure(com.glasser.android.feature.alumnos.domain.ErrorDeAlumno.SinConexion()) }

        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        // Los datos de Room siguen visibles
        assertEquals(1, estado.lista.size)
        // Pero el error está expuesto
        assertTrue(estado.errorSincro is com.glasser.android.feature.alumnos.domain.ErrorDeAlumno.SinConexion)
    }

    @Test
    fun `reintentar sincro limpia el error y vuelve a sincronizar`() = runTest(mainDispatcherRule.dispatcher) {
        repo.alSincronizar = { Result.failure(com.glasser.android.feature.alumnos.domain.ErrorDeAlumno.SinConexion()) }

        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.errorSincro != null)

        repo.alSincronizar = { Result.success(Unit) }
        viewModel.onReintentarSincro()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.errorSincro)
    }

    @Test
    fun `sincronizar se llama al iniciar el viewmodel`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(1, repo.sincronizacionesSolicitadas)
    }
}
