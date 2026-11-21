package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import com.glasser.android.testutil.FakeEngagementCoachRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alertaDePrueba
import com.glasser.android.testutil.alumnoEnTableroDePrueba
import com.glasser.android.testutil.tableroDePrueba
import java.time.Instant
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
class TableroViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val coach = FakeEngagementCoachRepository()
    private var ahora = Instant.parse("2026-11-03T12:00:00Z")

    private val sesion = FakeSesionRepository()

    private fun crearViewModel() = TableroViewModel(coach, sesion) { ahora }

    private val julia = alumnoEnTableroDePrueba("a-1", "Julia Pérez", inactivo = true)
    private val tomas = alumnoEnTableroDePrueba("a-2", "Tomás Medina")
    private val rodrigo = alumnoEnTableroDePrueba("a-3", "Rodrigo Luna", alertasAbiertas = listOf(alertaDePrueba(id = "al-1")))

    @Test
    fun `sin copia muestra el esqueleto y pasa a error al pasar el tope de 10 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarTablero = { awaitCancellation() }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()
        assertEquals(ContenidoDeTablero.Cargando, viewModel.uiState.value.contenido)

        advanceTimeBy(TOPE_DE_DESCARGA_MS + 1)
        runCurrent()
        assertEquals(ContenidoDeTablero.Error, viewModel.uiState.value.contenido)
    }

    @Test
    fun `con copia se ve al instante aunque el pedido siga en curso`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(julia, tomas)
        coach.alRefrescarTablero = { awaitCancellation() }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        val estado = viewModel.uiState.value
        assertTrue(estado.contenido is ContenidoDeTablero.Alumnos)
        assertTrue(estado.actualizando)
        assertEquals(AvisoDeTablero.Ninguno, estado.aviso)
    }

    @Test
    fun `agrupa en para mirar los inactivos o con alertas y deja el resto al dia conservando el orden`() =
        runTest(mainDispatcherRule.dispatcher) {
            coach.tablero.value = tableroDePrueba(julia, tomas, rodrigo)
            val viewModel = crearViewModel()
            viewModel.onAbierto()
            runCurrent()

            val contenido = viewModel.uiState.value.contenido as ContenidoDeTablero.Alumnos
            assertEquals(listOf("a-1", "a-3"), contenido.paraMirar.map { it.alumnoId })
            assertEquals(listOf("a-2"), contenido.alDia.map { it.alumnoId })
        }

    @Test
    fun `un tablero sin alumnos es el vacio y no el esqueleto`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba()
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        assertEquals(ContenidoDeTablero.Vacio, viewModel.uiState.value.contenido)
    }

    @Test
    fun `sin red y con copia deja la lista y avisa que son los ultimos datos`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(tomas)
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        val estado = viewModel.uiState.value
        assertTrue(estado.contenido is ContenidoDeTablero.Alumnos)
        assertEquals(AvisoDeTablero.SinConexion, estado.aviso)
        assertFalse(estado.actualizando)
    }

    @Test
    fun `sin red y sin copia es el estado sin conexion`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        assertEquals(ContenidoDeTablero.SinConexion, viewModel.uiState.value.contenido)
    }

    @Test
    fun `un error del servidor con copia muestra la lista con el banner de error`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(tomas)
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        assertEquals(AvisoDeTablero.ConError, viewModel.uiState.value.aviso)
        assertTrue(viewModel.uiState.value.contenido is ContenidoDeTablero.Alumnos)
    }

    @Test
    fun `abrir la pantalla refresca y un segundo aviso mientras hay un pedido en curso no duplica`() =
        runTest(mainDispatcherRule.dispatcher) {
            coach.alRefrescarTablero = { awaitCancellation() }
            val viewModel = crearViewModel()
            viewModel.onAbierto()
            runCurrent()
            viewModel.onAbierto()
            runCurrent()

            assertEquals(1, coach.refrescosDeTablero)
        }

    @Test
    fun `reintentar vuelve a pedir y sale del error`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()
        assertEquals(ContenidoDeTablero.Error, viewModel.uiState.value.contenido)

        coach.tablero.value = tableroDePrueba(tomas)
        coach.alRefrescarTablero = { Result.success(Unit) }
        viewModel.onReintentar()
        runCurrent()

        assertEquals(2, coach.refrescosDeTablero)
        assertEquals(AvisoDeTablero.Ninguno, viewModel.uiState.value.aviso)
        assertTrue(viewModel.uiState.value.contenido is ContenidoDeTablero.Alumnos)
    }

    @Test
    fun `volver antes de 60 segundos no vuelve a pedir pero despues si`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        ahora = ahora.plusSeconds(30)
        viewModel.onAbierto()
        runCurrent()
        assertEquals(1, coach.refrescosDeTablero)

        ahora = ahora.plusSeconds(31)
        viewModel.onAbierto()
        runCurrent()
        assertEquals(2, coach.refrescosDeTablero)
    }

    @Test
    fun `forzar salta el antirrebote y reintentar tambien`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        viewModel.onAbierto(forzar = true)
        runCurrent()
        assertEquals(2, coach.refrescosDeTablero)

        viewModel.onReintentar()
        runCurrent()
        assertEquals(3, coach.refrescosDeTablero)
    }

    @Test
    fun `mientras vuelve a pedir conserva el aviso y el error anteriores`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(tomas)
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()
        assertEquals(AvisoDeTablero.SinConexion, viewModel.uiState.value.aviso)

        coach.alRefrescarTablero = { awaitCancellation() }
        viewModel.onReintentar()
        runCurrent()

        assertTrue(viewModel.uiState.value.actualizando)
        assertEquals(AvisoDeTablero.SinConexion, viewModel.uiState.value.aviso)
    }

    @Test
    fun `sin copia el error anterior sigue mientras reintenta`() = runTest(mainDispatcherRule.dispatcher) {
        coach.alRefrescarTablero = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        viewModel.onAbierto()
        runCurrent()

        coach.alRefrescarTablero = { awaitCancellation() }
        viewModel.onReintentar()
        runCurrent()

        assertEquals(ContenidoDeTablero.Error, viewModel.uiState.value.contenido)
    }

    @Test
    fun `cerrar sesion solo abre el dialogo y cancelar lo cierra sin salir`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onCerrarSesion()
        runCurrent()
        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesion.llamadasLogout)

        viewModel.onCancelarCierreDeSesion()
        runCurrent()
        assertFalse(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesion.llamadasLogout)
    }

    @Test
    fun `confirmar el cierre llama al logout una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onConfirmarCierreDeSesion()
        runCurrent()
        assertEquals("sin diálogo abierto no hace nada", 0, sesion.llamadasLogout)

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        viewModel.onConfirmarCierreDeSesion()
        runCurrent()

        assertEquals(1, sesion.llamadasLogout)
    }

    @Test
    fun `si el logout falla el boton vuelve a estar disponible`() = runTest(mainDispatcherRule.dispatcher) {
        sesion.alLogout = { error("falló") }
        val viewModel = crearViewModel()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        runCurrent()

        val estado = viewModel.uiState.value
        assertFalse(estado.cerrandoSesion)
        assertFalse(estado.confirmandoCierre)
    }
}
