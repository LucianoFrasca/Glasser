package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import com.glasser.android.testutil.FakeEngagementAlumnoRepository
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.resumenDePrueba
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
class TuSemanaViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val engagement = FakeEngagementAlumnoRepository()
    private val entrenamientos = FakeEntrenamientoRepository()

    // El martes 3 de noviembre de 2026: la semana en curso empieza el lunes 2 y la última cerrada, el 26 de octubre.
    private val ultimaCerrada = LocalDate.of(2026, 10, 26)

    private fun crearViewModel() = TuSemanaViewModel(engagement, entrenamientos) { Instant.parse("2026-11-03T15:00:00Z") }

    @Test
    fun `arranca en la ultima semana cerrada y la pide`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ultimaCerrada, viewModel.uiState.value.semana)
        assertEquals(listOf<LocalDate?>(ultimaCerrada), engagement.semanasPedidas)
    }

    @Test
    fun `con copia en Room se ve al instante aunque el pedido siga en curso`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.ponerResumen(resumenDePrueba())
        engagement.alRefrescarResumen = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.Resumen(resumenDePrueba()), viewModel.uiState.value.contenido)
    }

    @Test
    fun `sin copia muestra el esqueleto y pasa a error al pasar el tope de 10 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarResumen = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()
        assertEquals(ContenidoDeSemana.Cargando, viewModel.uiState.value.contenido)

        advanceTimeBy(TOPE_DE_DESCARGA_MS + 1)
        runCurrent()
        assertEquals(ContenidoDeSemana.Error, viewModel.uiState.value.contenido)
    }

    @Test
    fun `un 204 en la ultima cerrada es el vacio sin navegacion y no un error`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarResumen = { Result.success(DescargaDeResumen.SinResumen) }
        val viewModel = crearViewModel()
        runCurrent()

        val estado = viewModel.uiState.value
        assertEquals(ContenidoDeSemana.SinResumenTodavia, estado.contenido)
        assertFalse(estado.mostrarNavegacion)
    }

    @Test
    fun `un 204 al ir hacia atras dice que no hay resumen de esa semana y frena la navegacion`() =
        runTest(mainDispatcherRule.dispatcher) {
            engagement.ponerResumen(resumenDePrueba())
            val viewModel = crearViewModel()
            runCurrent()
            engagement.alRefrescarResumen = { Result.success(DescargaDeResumen.SinResumen) }

            viewModel.onSemanaAnterior()
            runCurrent()

            val estado = viewModel.uiState.value
            assertEquals(ultimaCerrada.minusWeeks(1), estado.semana)
            assertEquals(ContenidoDeSemana.SinResumenDeEsaSemana, estado.contenido)
            assertFalse(estado.puedeIrALaAnterior)
            assertTrue(estado.puedeIrALaSiguiente)

            viewModel.onSemanaSiguiente()
            runCurrent()
            assertEquals(ultimaCerrada, viewModel.uiState.value.semana)
        }

    @Test
    fun `la semana siguiente esta deshabilitada en la ultima cerrada y el toque se ignora`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        assertFalse(viewModel.uiState.value.puedeIrALaSiguiente)
        viewModel.onSemanaSiguiente()
        runCurrent()

        assertEquals(ultimaCerrada, viewModel.uiState.value.semana)
    }

    @Test
    fun `hacia atras se detiene a las 12 semanas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        repeat(20) {
            viewModel.onSemanaAnterior()
            runCurrent()
        }

        assertEquals(ultimaCerrada.minusWeeks(SEMANAS_HACIA_ATRAS), viewModel.uiState.value.semana)
        assertFalse(viewModel.uiState.value.puedeIrALaAnterior)
    }

    @Test
    fun `sin red con copia muestra el aviso de conexion y sin copia el estado de sin conexion`() =
        runTest(mainDispatcherRule.dispatcher) {
            engagement.alRefrescarResumen = { Result.failure(ErrorDeEngagement.SinConexion()) }
            val viewModel = crearViewModel()
            runCurrent()
            assertEquals(ContenidoDeSemana.SinConexion, viewModel.uiState.value.contenido)

            engagement.ponerResumen(resumenDePrueba())
            runCurrent()
            assertEquals(
                ContenidoDeSemana.Resumen(resumenDePrueba(), AvisoDeResumen.SinConexion),
                viewModel.uiState.value.contenido,
            )
        }

    @Test
    fun `un error del servidor con copia la mantiene y lo avisa`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.ponerResumen(resumenDePrueba())
        engagement.alRefrescarResumen = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(
            ContenidoDeSemana.Resumen(resumenDePrueba(), AvisoDeResumen.ConError),
            viewModel.uiState.value.contenido,
        )
    }

    @Test
    fun `sin consentimiento no hay resumen ni navegacion`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarResumen = { Result.failure(ErrorDeEngagement.SinConsentimiento()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(ContenidoDeSemana.SinConsentimiento, viewModel.uiState.value.contenido)
        assertFalse(viewModel.uiState.value.mostrarNavegacion)
    }

    @Test
    fun `reintentar vuelve a pedir la semana que se esta viendo`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarResumen = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        runCurrent()
        engagement.alRefrescarResumen = { Result.success(DescargaDeResumen.Disponible(ultimaCerrada)) }
        engagement.ponerResumen(resumenDePrueba())

        viewModel.onReintentar()
        runCurrent()

        assertEquals(listOf<LocalDate?>(ultimaCerrada, ultimaCerrada), engagement.semanasPedidas)
        assertEquals(ContenidoDeSemana.Resumen(resumenDePrueba()), viewModel.uiState.value.contenido)
    }

    @Test
    fun `los registros sin enviar se reflejan en el estado`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()
        entrenamientos.ponerEstadoDeEnvio(
            EstadoDeEnvio(seriesSinEnviar = 2, hayOtrasOperacionesSinEnviar = false, seriesRechazadas = 0),
        )
        runCurrent()

        assertTrue(viewModel.uiState.value.hayRegistrosSinEnviar)
    }
}
