package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.sesionDePrueba
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Resumen: lo que sale de Room al terminar un entrenamiento (spec §8). */
@OptIn(ExperimentalCoroutinesApi::class)
class ResumenViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repositorio = FakeEntrenamientoRepository()
    private val sesiones = FakeSesionRepository(
        sesionInicial = Sesion(
            id = "alumno-1",
            nombre = "Tomás Medina",
            email = "tomas@mail.com",
            rol = Rol.ALUMNO,
            coachId = "coach-1",
        ),
    )
    private val conectividad = FakeConectividad()

    private val inicio = Instant.parse("2026-10-26T17:30:00Z")
    private val fin = Instant.parse("2026-10-26T18:22:00Z")

    private val finalizada = sesionDePrueba(
        ejercicios = listOf(ejercicioDeSesionDePrueba("er1"), ejercicioDeSesionDePrueba("er2")),
        posicionDelDia = 1,
        nombreDelDia = "Espalda",
        iniciadoEn = inicio,
        finalizadoEn = fin,
    )

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel(entrenamientoId: String = "e1") = ResumenViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to entrenamientoId)),
        repositorio = repositorio,
        sesionRepository = sesiones,
        conectividad = conectividad,
    )

    private fun ResumenViewModel.contenido() = uiState.value as ResumenUiState.Contenido

    @Test
    fun `hasta que Room responde no hay nada que mostrar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        val viewModel = crearViewModel()

        assertEquals(ResumenUiState.Cargando, viewModel.uiState.value)

        runCurrent()
        assertEquals(ResumenUiState.Contenido::class, viewModel.uiState.value::class)
    }

    @Test
    fun `una sesion que no existe o es de otra cuenta no se puede abrir`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel("no-existe")
        repositorio.ponerSesion(finalizada)
        advanceUntilIdle()

        assertEquals(ResumenUiState.NoDisponible, viewModel.uiState.value)
    }

    @Test
    fun `una sesion que todavia esta en curso no tiene resumen`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada.copy(finalizadoEn = null))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(ResumenUiState.NoDisponible, viewModel.uiState.value)
    }

    @Test
    fun `muestra el titular con el primer nombre, el dia, el volumen, las series y la duracion`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(finalizada)
            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("s1", pesoCentesimasKg = 6_000, repeticiones = 10, envio = EstadoEnvioSerie.ENVIADA),
                    serieRegistradaDePrueba("s2", pesoCentesimasKg = 6_000, repeticiones = 9, orden = 2, envio = EstadoEnvioSerie.ENVIADA),
                    serieRegistradaDePrueba("s3", ejercicioRutinaId = "er2", pesoCentesimasKg = 8_000, repeticiones = 12, orden = 3, envio = EstadoEnvioSerie.ENVIADA),
                ),
            )
            val viewModel = crearViewModel()
            advanceUntilIdle()

            val contenido = viewModel.contenido()
            assertEquals("Tomás", contenido.nombre)
            assertEquals(2, contenido.posicionDelDia)
            assertEquals("Espalda", contenido.nombreDelDia)
            assertEquals(2_100, contenido.volumenKg)
            assertEquals(3, contenido.series)
            assertEquals(DuracionDelResumen.Minutos(52), contenido.duracion)
        }

    @Test
    fun `una sesion sin series muestra ceros y la duracion`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada.copy(finalizadoEn = inicio.plusSeconds(20)))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val contenido = viewModel.contenido()
        assertEquals(0, contenido.volumenKg)
        assertEquals(0, contenido.series)
        assertEquals(DuracionDelResumen.MenosDeUnMinuto, contenido.duracion)
        assertEquals(EnvioDelResumen.ENVIADO, contenido.envio)
    }

    @Test
    fun `solo cuenta las series de este entrenamiento`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("s1", entrenamientoId = "e1", pesoCentesimasKg = 1_000, repeticiones = 10),
                serieRegistradaDePrueba("s2", entrenamientoId = "otro", pesoCentesimasKg = 9_000, repeticiones = 10, orden = 2),
            ),
        )
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(1, viewModel.contenido().series)
        assertEquals(100, viewModel.contenido().volumenKg)
    }

    @Test
    fun `el titular no nombra a nadie si no hay nombre`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        val viewModel = crearViewModel()
        advanceUntilIdle()

        sesiones.emitirSesion(sesiones.sesionEnMemoria!!.copy(nombre = "  "))
        advanceUntilIdle()
        assertNull(viewModel.contenido().nombre)

        sesiones.emitirSesion(null)
        advanceUntilIdle()
        assertNull(viewModel.contenido().nombre)
    }

    @Test
    fun `con todo enviado dice guardado y enviado`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.ENVIADA)))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EnvioDelResumen.ENVIADO, viewModel.contenido().envio)
        assertEquals(0, viewModel.contenido().seriesRechazadas)
    }

    @Test
    fun `con series pendientes y conexion dice que se esta enviando`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.PENDIENTE)))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EnvioDelResumen.ENVIANDO, viewModel.contenido().envio)
    }

    @Test
    fun `con series pendientes y sin conexion dice que se envia cuando haya conexion`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.PENDIENTE)))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EnvioDelResumen.GUARDADO_SIN_CONEXION, viewModel.contenido().envio)
    }

    @Test
    fun `sin series pendientes pero con la operacion de finalizar sin enviar tampoco dice enviado`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(finalizada)
            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.ENVIADA)))
            repositorio.ponerEstadoDeEnvio(EstadoDeEnvio(seriesSinEnviar = 0, hayOtrasOperacionesSinEnviar = true, seriesRechazadas = 0))
            val viewModel = crearViewModel()
            advanceUntilIdle()

            assertEquals(EnvioDelResumen.ENVIANDO, viewModel.contenido().envio)
        }

    @Test
    fun `la linea pasa a enviado cuando la cola termina`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.PENDIENTE)))
        repositorio.ponerEstadoDeEnvio(EstadoDeEnvio(seriesSinEnviar = 1, hayOtrasOperacionesSinEnviar = true, seriesRechazadas = 0))
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(EnvioDelResumen.ENVIANDO, viewModel.contenido().envio)

        repositorio.cambiarEnvio("s1", EstadoEnvioSerie.ENVIADA)
        repositorio.ponerEstadoDeEnvio(EstadoDeEnvio.TODO_ENVIADO)
        advanceUntilIdle()

        assertEquals(EnvioDelResumen.ENVIADO, viewModel.contenido().envio)
    }

    @Test
    fun `con series rechazadas cuenta las de este entrenamiento y no hay linea de enviado`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(finalizada)
            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.RECHAZADA),
                    serieRegistradaDePrueba("s2", orden = 2, envio = EstadoEnvioSerie.RECHAZADA),
                    serieRegistradaDePrueba("s3", orden = 3, envio = EstadoEnvioSerie.ENVIADA),
                    serieRegistradaDePrueba("s4", entrenamientoId = "otro", orden = 4, envio = EstadoEnvioSerie.RECHAZADA),
                ),
            )
            val viewModel = crearViewModel()
            advanceUntilIdle()

            assertEquals(2, viewModel.contenido().seriesRechazadas)
            assertNull(viewModel.contenido().envio)
        }

    @Test
    fun `con rechazadas y pendientes la linea de pendiente va debajo del banner`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.RECHAZADA),
                serieRegistradaDePrueba("s2", orden = 2, envio = EstadoEnvioSerie.PENDIENTE),
            ),
        )
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(1, viewModel.contenido().seriesRechazadas)
        assertEquals(EnvioDelResumen.ENVIANDO, viewModel.contenido().envio)
    }

    @Test
    fun `al volver a la pantalla se consulta de nuevo si hay conexion`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(finalizada)
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", envio = EstadoEnvioSerie.PENDIENTE)))
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(EnvioDelResumen.ENVIANDO, viewModel.contenido().envio)

        conectividad.conectado = false
        viewModel.onPantallaVisible()
        advanceUntilIdle()

        assertEquals(EnvioDelResumen.GUARDADO_SIN_CONEXION, viewModel.contenido().envio)
    }

    // Ejercicios cambiados y extra (D-96, spec 13.6)

    private val fondosEnLugarDeEr1 = ejercicioDeSesionDePrueba("er1").copy(
        origen = OrigenDeEjercicio.REEMPLAZO,
        ejercicioId = "cat-fondos",
        nombre = "Fondos en banco",
        reemplazaA = "Ejercicio er1",
    )
    private val face = extraDePrueba("x1", ejercicioId = "cat-face", nombre = "Face pull")
    private val otroExtra = extraDePrueba("x2", ejercicioId = "cat-otro", nombre = "Otro")

    @Test
    fun `cuenta los reemplazos y los extras que tienen series y suma todas las series a los numeros`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(
                finalizada.copy(ejercicios = listOf(fondosEnLugarDeEr1, ejercicioDeSesionDePrueba("er2"), face, otroExtra)),
            )
            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("a1", "er1", orden = 1, pesoCentesimasKg = 4_000, repeticiones = 10),
                    serieDeExtra("b1", "cat-face", orden = 2).copy(pesoCentesimasKg = 2_000, repeticiones = 10),
                    serieDeExtra("b2", "cat-face", orden = 3).copy(pesoCentesimasKg = 2_000, repeticiones = 10),
                ),
            )
            val viewModel = crearViewModel()
            advanceUntilIdle()

            val contenido = viewModel.contenido()
            assertEquals(1, contenido.ejerciciosCambiados)
            // El extra sin series no quedó registrado y no cuenta.
            assertEquals(1, contenido.ejerciciosExtra)
            assertEquals(3, contenido.series)
            assertEquals(800, contenido.volumenKg)
        }

    @Test
    fun `un reemplazo sin series no cuenta y sin cambios ni extras no hay ninguna linea`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(finalizada.copy(ejercicios = listOf(fondosEnLugarDeEr1, ejercicioDeSesionDePrueba("er2"))))
            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("b1", "er2", orden = 1)))
            val viewModel = crearViewModel()
            advanceUntilIdle()

            assertEquals(0, viewModel.contenido().ejerciciosCambiados)
            assertEquals(0, viewModel.contenido().ejerciciosExtra)
        }
}
