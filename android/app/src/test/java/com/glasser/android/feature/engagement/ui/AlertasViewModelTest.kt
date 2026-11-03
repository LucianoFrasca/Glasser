package com.glasser.android.feature.engagement.ui

import app.cash.turbine.test
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import com.glasser.android.testutil.FakeEngagementCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alertaDePrueba
import com.glasser.android.testutil.alumnoEnTableroDePrueba
import com.glasser.android.testutil.tableroDePrueba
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
class AlertasViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val coach = FakeEngagementCoachRepository()

    private val inactividad = alertaDePrueba(id = "al-1", tipo = TipoDeAlerta.INACTIVIDAD, valor = 5)
    private val racha = alertaDePrueba(id = "al-2", tipo = TipoDeAlerta.RACHA_PERDIDA, valor = 7)
    private val sinEntrenar = alertaDePrueba(
        id = "al-3",
        tipo = TipoDeAlerta.SIN_ENTRENAR,
        semanaInicio = LocalDate.of(2026, 10, 26),
        valor = null,
    )

    private fun crearViewModel(alumnoId: String = "alumno-1") = AlertasViewModel(coach).also { it.iniciar(alumnoId) }

    private fun AlertasViewModel.lista() = uiState.value.pantalla as PantallaDeAlertas.Lista

    @Test
    fun `agruparAlertas junta la inactividad con la racha de su semana y deja las demas solas`() {
        val otraSemana = alertaDePrueba(id = "al-4", tipo = TipoDeAlerta.RACHA_PERDIDA, semanaInicio = LocalDate.of(2026, 10, 26))

        val tarjetas = agruparAlertas(listOf(inactividad, racha, sinEntrenar, otraSemana))

        assertEquals(listOf("al-1", "al-3", "al-4"), tarjetas.map { it.id })
        assertEquals("al-2", tarjetas[0].racha?.id)
        assertEquals(listOf("al-1", "al-2"), tarjetas[0].ids)
        assertEquals(null, tarjetas[2].racha)
    }

    @Test
    fun `agruparAlertas no junta alertas de distinto estado`() {
        val rachaVista = racha.copy(estado = EstadoDeAlerta.VISTA)

        val tarjetas = agruparAlertas(listOf(inactividad, rachaVista))

        assertEquals(listOf("al-1", "al-2"), tarjetas.map { it.id })
    }

    @Test
    fun `iniciar pide las alertas del alumno y las separa en abiertas y vistas`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(inactividad, sinEntrenar.copy(estado = EstadoDeAlerta.VISTA)))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(listOf("alumno-1"), coach.alertasPedidas)
        assertEquals(listOf("al-1"), viewModel.lista().abiertas.map { it.id })
        assertEquals(listOf("al-3"), viewModel.lista().vistas.map { it.id })
    }

    @Test
    fun `iniciar de nuevo con el mismo alumno no vuelve a pedir`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.iniciar("alumno-1")
        runCurrent()

        assertEquals(1, coach.alertasPedidas.size)
    }

    @Test
    fun `el nombre sale del tablero cacheado`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(alumnoEnTableroDePrueba("alumno-1", "Julia Pérez"))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals("Julia Pérez", viewModel.uiState.value.nombre)
    }

    @Test
    fun `sin copia muestra el esqueleto y pasa a error al pasar el tope de 10 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarAlertas = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()
        assertEquals(PantallaDeAlertas.Cargando, viewModel.uiState.value.pantalla)

        advanceTimeBy(TOPE_DE_DESCARGA_MS + 1)
        runCurrent()
        assertEquals(PantallaDeAlertas.Error, viewModel.uiState.value.pantalla)
    }

    @Test
    fun `sin red y sin copia es sin conexion y con copia deja las alertas y deshabilita marcar vista`() =
        runTest(mainDispatcherRule.dispatcher) {
            coach.alRefrescarAlertas = { Result.failure(ErrorDeEngagement.SinConexion()) }
            val sinCopia = crearViewModel("alumno-2")
            runCurrent()
            assertEquals(PantallaDeAlertas.SinConexion, sinCopia.uiState.value.pantalla)

            coach.ponerAlertas("alumno-1", listOf(inactividad))
            val conCopia = crearViewModel()
            runCurrent()
            assertTrue(conCopia.uiState.value.pantalla is PantallaDeAlertas.Lista)
            assertEquals(AvisoDeAlertas.SinConexion, conCopia.uiState.value.aviso)
            assertFalse(conCopia.uiState.value.puedeMarcar)
        }

    @Test
    fun `sin red marcar vista se ignora y no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(inactividad))
        coach.alRefrescarAlertas = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onMarcarVista("al-1")
        runCurrent()

        assertTrue(coach.alertasMarcadas.isEmpty())
    }

    @Test
    fun `un 404 al bajar la lista es alumno no disponible`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarAlertas = { Result.failure(ErrorDeEngagement.NoEncontrado()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(PantallaDeAlertas.NoEncontrado, viewModel.uiState.value.pantalla)
    }

    @Test
    fun `marcar vista pasa la alerta a vistas con el dato del servidor y avisa una vez`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(sinEntrenar))
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onMarcarVista("al-3")
            runCurrent()

            assertEquals(AlertasEvento.AlertaMarcada, awaitItem())
            assertTrue(viewModel.lista().abiertas.isEmpty())
            assertEquals(listOf("al-3"), viewModel.lista().vistas.map { it.id })
            assertTrue(viewModel.uiState.value.marcando.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `una tarjeta con inactividad y racha marca las dos alertas`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(inactividad, racha))
        val viewModel = crearViewModel()
        runCurrent()
        assertEquals(1, viewModel.lista().abiertas.size)

        viewModel.onMarcarVista("al-1")
        runCurrent()

        assertEquals(listOf("alumno-1" to "al-1", "alumno-1" to "al-2"), coach.alertasMarcadas)
        assertTrue(viewModel.lista().abiertas.isEmpty())
    }

    @Test
    fun `mientras una tarjeta se marca el segundo toque se ignora y la otra sigue disponible`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(inactividad, sinEntrenar))
        coach.alMarcarVista = { _, _ -> awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onMarcarVista("al-1")
        runCurrent()
        viewModel.onMarcarVista("al-1")
        runCurrent()

        assertEquals(setOf("al-1"), viewModel.uiState.value.marcando)
        assertEquals(1, coach.alertasMarcadas.size)

        viewModel.onMarcarVista("al-3")
        runCurrent()
        assertEquals(setOf("al-1", "al-3"), viewModel.uiState.value.marcando)
    }

    @Test
    fun `un error al marcar deja la tarjeta abierta con su mensaje y la haptica de rechazo`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(sinEntrenar))
        coach.alMarcarVista = { _, _ -> Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onMarcarVista("al-3")
            runCurrent()

            assertEquals(AlertasEvento.NoSePudoMarcar, awaitItem())
            assertEquals(ErrorAlMarcar.NoSePudo, viewModel.uiState.value.errores["al-3"])
            assertEquals(1, viewModel.lista().abiertas.size)
            assertTrue(viewModel.uiState.value.marcando.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin red al marcar deshabilita el boton sin mostrar un error en la tarjeta`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(sinEntrenar))
        coach.alMarcarVista = { _, _ -> Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onMarcarVista("al-3")
        runCurrent()

        assertFalse(viewModel.uiState.value.puedeMarcar)
        assertTrue(viewModel.uiState.value.errores.isEmpty())
    }

    @Test
    fun `un 404 al marcar dice que ya no esta disponible y vuelve a bajar la lista`() = runTest(mainDispatcherRule.dispatcher) {
        coach.ponerAlertas("alumno-1", listOf(sinEntrenar))
        coach.alMarcarVista = { _, _ -> Result.failure(ErrorDeEngagement.NoEncontrado()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onMarcarVista("al-3")
        runCurrent()

        assertEquals(ErrorAlMarcar.YaNoDisponible, viewModel.uiState.value.errores["al-3"])
        assertEquals(2, coach.alertasPedidas.size)
    }
}
