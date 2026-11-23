package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.ui.Actualizacion
import com.glasser.android.feature.engagement.ui.RachaUiState
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.FakeEngagementAlumnoRepository
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.FakeRutinaAlumnoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.rachaDePrueba
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** La tarjeta de racha de Hoy: estados, refresco al abrir con antirrebote de 60 s y zona horaria. */
@OptIn(ExperimentalCoroutinesApi::class)
class InicioAlumnoRachaTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val engagement = FakeEngagementAlumnoRepository()
    private val entrenamientos = FakeEntrenamientoRepository()
    private var ahora = Instant.parse("2026-11-03T12:00:00Z")
    private val conectividad = FakeConectividad()

    private fun crearViewModel() = InicioAlumnoViewModel(
        FakeRutinaAlumnoRepository(),
        entrenamientos,
        FakeSesionRepository(
            sesionInicial = Sesion(id = "a-1", nombre = "Tomás Medina", email = "t@mail.com", rol = Rol.ALUMNO, coachId = "c-1"),
        ),
        conectividad,
        FakeEjercicioRepository(),
        engagement,
    ) { ahora }

    @Test
    fun `sin copia y con el pedido en curso muestra el esqueleto sin bloquear Hoy`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarRacha = { awaitCancellation() }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(RachaUiState.Cargando, viewModel.uiState.value.racha)
    }

    @Test
    fun `con copia en Room se muestra al instante y sin aviso de actualizacion`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.racha.value = rachaDePrueba()
        engagement.alRefrescarRacha = { awaitCancellation() }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(RachaUiState.Contenido(rachaDePrueba()), viewModel.uiState.value.racha)
    }

    @Test
    fun `al abrir Hoy informa la zona horaria antes de bajar la racha`() = runTest(mainDispatcherRule.dispatcher) {
        val orden = mutableListOf<String>()
        engagement.alInformarZona = { orden += "zona"; Result.success(Unit) }
        engagement.alRefrescarRacha = { orden += "racha"; Result.success(Unit) }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(listOf("zona", "racha"), orden)
    }

    @Test
    fun `una segunda apertura antes de 60 segundos no vuelve a pedir y despues si`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()
        ahora = ahora.plusSeconds(59)
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(1, engagement.refrescosDeRacha)
        assertEquals(1, engagement.zonasInformadas)

        ahora = ahora.plusSeconds(1)
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(2, engagement.refrescosDeRacha)
    }

    @Test
    fun `un fallo de la zona horaria no impide bajar la racha`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alInformarZona = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(1, engagement.refrescosDeRacha)
    }

    @Test
    fun `sin red y con copia avisa que el dato puede estar viejo sin error`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.racha.value = rachaDePrueba()
        engagement.alRefrescarRacha = { Result.failure(ErrorDeEngagement.SinConexion()) }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(
            RachaUiState.Contenido(rachaDePrueba(), Actualizacion.SinConexion),
            viewModel.uiState.value.racha,
        )
    }

    @Test
    fun `un error del servidor con copia mantiene la racha y lo dice`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.racha.value = rachaDePrueba()
        engagement.alRefrescarRacha = { Result.failure(ErrorDeEngagement.Inesperado()) }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()

        assertEquals(Actualizacion.ConError, (viewModel.uiState.value.racha as RachaUiState.Contenido).actualizacion)
    }

    @Test
    fun `sin copia y sin red o con error queda sin datos y Reintentar no espera el antirrebote`() =
        runTest(mainDispatcherRule.dispatcher) {
            engagement.alRefrescarRacha = { Result.failure(ErrorDeEngagement.SinConexion()) }
            val viewModel = crearViewModel()
            viewModel.onHoyVisible()
            runCurrent()
            assertEquals(RachaUiState.SinDatos(sinConexion = true), viewModel.uiState.value.racha)

            engagement.alRefrescarRacha = { Result.failure(ErrorDeEngagement.Inesperado()) }
            viewModel.onReintentarRacha()
            runCurrent()
            assertEquals(RachaUiState.SinDatos(sinConexion = false), viewModel.uiState.value.racha)
            assertEquals(2, engagement.refrescosDeRacha)
        }

    @Test
    fun `si el pedido tarda mas de 10 segundos sin copia pasa a error`() = runTest(mainDispatcherRule.dispatcher) {
        engagement.alRefrescarRacha = { awaitCancellation() }
        val viewModel = crearViewModel()
        viewModel.onHoyVisible()
        runCurrent()
        advanceTimeBy(TOPE_DE_DESCARGA_MS + 1)
        runCurrent()

        assertEquals(RachaUiState.SinDatos(sinConexion = false), viewModel.uiState.value.racha)
    }

    @Test
    fun `con registros sin enviar la tarjeta lo sabe pero solo despues del retraso de Hoy`() =
        runTest(mainDispatcherRule.dispatcher) {
            engagement.racha.value = rachaDePrueba(enRiesgoHoy = true)
            val viewModel = crearViewModel()
            runCurrent()
            entrenamientos.ponerEstadoDeEnvio(
                EstadoDeEnvio(seriesSinEnviar = 1, hayOtrasOperacionesSinEnviar = false, seriesRechazadas = 0),
            )
            runCurrent()
            assertEquals(false, (viewModel.uiState.value.racha as RachaUiState.Contenido).hayPendientes)

            advanceTimeBy(RETARDO_DE_PENDIENTE_EN_HOY.toMillis() + 1)
            runCurrent()
            assertTrue((viewModel.uiState.value.racha as RachaUiState.Contenido).hayPendientes)
        }

    @Test
    fun `si la racha no se pudo actualizar sin conexion al volver la red se pide de nuevo y el aviso se va`() =
        runTest(mainDispatcherRule.dispatcher) {
            conectividad.conectado = false
            engagement.racha.value = rachaDePrueba()
            engagement.alRefrescarRacha = { Result.failure(ErrorDeEngagement.SinConexion()) }
            val viewModel = crearViewModel()
            viewModel.onHoyVisible()
            runCurrent()
            assertEquals(
                RachaUiState.Contenido(rachaDePrueba(), Actualizacion.SinConexion),
                viewModel.uiState.value.racha,
            )

            engagement.alRefrescarRacha = { Result.success(Unit) }
            conectividad.conectado = true
            runCurrent()

            assertEquals(RachaUiState.Contenido(rachaDePrueba()), viewModel.uiState.value.racha)
        }
}
