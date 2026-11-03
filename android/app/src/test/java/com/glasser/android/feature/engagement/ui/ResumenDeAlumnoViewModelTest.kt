package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import com.glasser.android.testutil.FakeEngagementCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alumnoEnTableroDePrueba
import com.glasser.android.testutil.resumenDePrueba
import com.glasser.android.testutil.tableroDePrueba
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ResumenDeAlumnoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val coach = FakeEngagementCoachRepository()

    // El martes 3 de noviembre de 2026: la última semana cerrada empieza el lunes 26 de octubre.
    private val ultimaCerrada = LocalDate.of(2026, 10, 26)

    private fun crearViewModel() =
        ResumenDeAlumnoViewModel(coach) { Instant.parse("2026-11-03T15:00:00Z") }.also { it.iniciar("alumno-1") }

    private fun ResumenDeAlumnoViewModel.contenido() = uiState.value.semana.contenido

    @Test
    fun `arranca en la ultima semana cerrada del alumno y la pide`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ultimaCerrada, viewModel.uiState.value.semana.semana)
        assertEquals(listOf<Pair<String, LocalDate?>>("alumno-1" to ultimaCerrada), coach.semanasPedidas)
    }

    @Test
    fun `con copia en Room se ve al instante con el nombre del tablero`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(alumnoEnTableroDePrueba("alumno-1", "Julia Pérez"))
        coach.ponerResumen("alumno-1", resumenDePrueba())
        coach.alRefrescarResumen = { _, _ -> awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.Resumen(resumenDePrueba()), viewModel.contenido())
        assertEquals("Julia Pérez", viewModel.uiState.value.nombre)
    }

    @Test
    fun `sin copia muestra el esqueleto y pasa a error al pasar el tope de 10 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarResumen = { _, _ -> awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()
        assertEquals(ContenidoDeSemana.Cargando, viewModel.contenido())

        advanceTimeBy(TOPE_DE_DESCARGA_MS + 1)
        runCurrent()
        assertEquals(ContenidoDeSemana.Error, viewModel.contenido())
    }

    @Test
    fun `un 204 en la ultima cerrada es el vacio sin navegacion`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarResumen = { _, _ -> Result.success(DescargaDeResumen.SinResumen) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.SinResumenTodavia, viewModel.contenido())
        assertFalse(viewModel.uiState.value.semana.mostrarNavegacion)
    }

    @Test
    fun `un 204 al ir hacia atras frena la navegacion y volver a la siguiente la recupera`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerResumen("alumno-1", resumenDePrueba())
        val viewModel = crearViewModel()
        runCurrent()
        coach.alRefrescarResumen = { _, _ -> Result.success(DescargaDeResumen.SinResumen) }

        viewModel.onSemanaAnterior()
        runCurrent()

        val estado = viewModel.uiState.value.semana
        assertEquals(ultimaCerrada.minusWeeks(1), estado.semana)
        assertEquals(ContenidoDeSemana.SinResumenDeEsaSemana, estado.contenido)
        assertFalse(estado.puedeIrALaAnterior)

        viewModel.onSemanaSiguiente()
        runCurrent()
        assertEquals(ultimaCerrada, viewModel.uiState.value.semana.semana)
        assertEquals("alumno-1" to ultimaCerrada.minusWeeks(1), coach.semanasPedidas.last { it.second != ultimaCerrada })
    }

    @Test
    fun `la semana siguiente esta deshabilitada en la ultima cerrada y el toque se ignora`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onSemanaSiguiente()
        runCurrent()

        assertEquals(1, coach.semanasPedidas.size)
    }

    @Test
    fun `un 404 es alumno no disponible aunque haya una copia vieja`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerResumen("alumno-1", resumenDePrueba())
        coach.alRefrescarResumen = { _, _ -> Result.failure(ErrorDeEngagement.NoEncontrado()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.NoDisponible, viewModel.contenido())
        assertFalse(viewModel.uiState.value.semana.mostrarNavegacion)
    }

    @Test
    fun `un resumen que baja bien pero Room no muestra porque el alumno salio del tablero es no disponible`() =
        runTest(mainDispatcherRule.dispatcher) {
            coach.tablero.value = tableroDePrueba(alumnoEnTableroDePrueba("otro-alumno", "Tomás Medina"))
            val viewModel = crearViewModel()
            runCurrent()

            assertEquals(ContenidoDeSemana.NoDisponible, viewModel.contenido())
        }

    @Test
    fun `sin red muestra la copia con aviso y sin copia el estado sin conexion`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarResumen = { _, _ -> Result.failure(ErrorDeEngagement.SinConexion()) }
        val sinCopia = crearViewModel()
        runCurrent()
        assertEquals(ContenidoDeSemana.SinConexion, sinCopia.contenido())

        coach.ponerResumen("alumno-1", resumenDePrueba())
        runCurrent()
        assertEquals(ContenidoDeSemana.Resumen(resumenDePrueba(), AvisoDeResumen.SinConexion), sinCopia.contenido())
    }

    @Test
    fun `un 409 es sin consentimiento y no un error`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarResumen = { _, _ -> Result.failure(ErrorDeEngagement.SinConsentimiento()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.SinConsentimiento, viewModel.contenido())
        assertTrue(viewModel.uiState.value.semana.hayRegistrosSinEnviar.not())
    }

    @Test
    fun `sin tablero cacheado un resumen que baja bien pero Room no muestra es no disponible y no queda cargando`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            runCurrent()

            assertEquals(ContenidoDeSemana.NoDisponible, viewModel.contenido())
        }

    @Test
    fun `sinAlumno es no disponible sin navegacion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = ResumenDeAlumnoViewModel(coach) { Instant.parse("2026-11-03T15:00:00Z") }

        assertEquals(ContenidoDeSemana.NoDisponible, viewModel.sinAlumno.semana.contenido)
        assertFalse(viewModel.sinAlumno.semana.mostrarNavegacion)
    }
}
