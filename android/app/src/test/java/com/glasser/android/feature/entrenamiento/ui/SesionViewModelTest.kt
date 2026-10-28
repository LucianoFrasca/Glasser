package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeDescansoRepository
import com.glasser.android.testutil.descansoDePrueba
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.sesionDePrueba
import com.glasser.android.testutil.ultimaVezDePrueba
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SesionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val inicio = Instant.parse("2026-10-26T18:00:00Z")
    private val repositorio = FakeEntrenamientoRepository(ahora = { inicio })
    private val conectividad = FakeConectividad()
    private val descansos = FakeDescansoRepository()

    private val press = ejercicioDeSesionDePrueba("er1", nombre = "Press de banca", series = 3, cargaSugeridaKg = 60.0, nota = "Pausa abajo")
    private val aperturas = ejercicioDeSesionDePrueba("er2", nombre = "Aperturas", series = 2)
    private val fondos = ejercicioDeSesionDePrueba("er3", nombre = "Fondos", series = 1)

    // El reloj sigue al tiempo virtual del test: así el antirrebote se prueba sin esperar.
    private fun reloj(): () -> Instant = { inicio.plusMillis(mainDispatcherRule.dispatcher.scheduler.currentTime) }

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel() = SesionViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to "e1")),
        repositorio = repositorio,
        descansos = descansos,
        conectividad = conectividad,
        reloj = reloj(),
    )

    private fun SesionViewModel.contenido() = uiState.value as SesionUiState.Contenido

    private fun ponerSesionConTresEjercicios() {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, aperturas, fondos), posicionDelDia = 1, nombreDelDia = "Espalda"))
    }

    @Test
    fun `hasta que Room responde se ve la carga y despues la sesion con su dia`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        assertEquals(SesionUiState.Cargando, viewModel.uiState.value)

        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals(2, contenido.posicionDelDia)
        assertEquals("Espalda", contenido.nombreDelDia)
        assertEquals(listOf("Press de banca", "Aperturas", "Fondos"), contenido.ejercicios.map { it.nombre })
        assertEquals(listOf(1, 2, 3), contenido.ejercicios.map { it.numero })
    }

    @Test
    fun `una sesion que no existe o sin ejercicios no se puede abrir`() = runTest(mainDispatcherRule.dispatcher) {
        val sinSesion = crearViewModel()
        runCurrent()
        assertEquals(SesionUiState.NoDisponible, sinSesion.uiState.value)

        repositorio.ponerSesion(sesionDePrueba(ejercicios = emptyList()))
        runCurrent()
        assertEquals(SesionUiState.NoDisponible, sinSesion.uiState.value)
    }

    @Test
    fun `el ejercicio actual es el primero con series sin completar y los demas son completos o pendientes`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesionConTresEjercicios()
            repositorio.ponerSeries(
                List(3) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1, envio = EstadoEnvioSerie.ENVIADA) } +
                    serieRegistradaDePrueba("c1", "er3", orden = 4, envio = EstadoEnvioSerie.ENVIADA),
            )
            val viewModel = crearViewModel()
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals(
                listOf(EstadoDeEjercicio.COMPLETO, EstadoDeEjercicio.ACTUAL, EstadoDeEjercicio.COMPLETO),
                contenido.ejercicios.map { it.estado },
            )
            assertEquals(ProximaSerie("er2", "Aperturas", numero = 1), contenido.proxima)
            assertEquals(2, contenido.seriesQueFaltan)
            assertTrue(contenido.hayAlgunaSerie)
        }

    @Test
    fun `con todo hecho no hay proxima serie y el pie pasa a finalizar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondos)))
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("c1", "er3", orden = 1, envio = EstadoEnvioSerie.ENVIADA)))
        val viewModel = crearViewModel()
        runCurrent()

        assertNull(viewModel.contenido().proxima)
        assertEquals(0, viewModel.contenido().seriesQueFaltan)
        assertEquals(EstadoDeEjercicio.COMPLETO, viewModel.contenido().ejercicios.single().estado)
    }

    @Test
    fun `la proxima serie de un ejercicio con series hechas es la siguiente y las extra siguen sumando`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesionConTresEjercicios()
            repositorio.ponerSeries(List(2) { serieRegistradaDePrueba("a$it", "er1", orden = it + 1, envio = EstadoEnvioSerie.ENVIADA) })
            val viewModel = crearViewModel()
            runCurrent()

            assertEquals(ProximaSerie("er1", "Press de banca", numero = 3), viewModel.contenido().proxima)
            assertEquals(2, viewModel.contenido().ejercicios[0].seriesHechas)
        }

    @Test
    fun `cada tarjeta trae sus parametros, la carga sugerida, la nota y la ultima vez`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerUltimaVez(mapOf("cat-er1" to ultimaVezDePrueba("cat-er1", 6_000 to 10, 5_500 to 8)))
        val viewModel = crearViewModel()
        runCurrent()

        val primero = viewModel.contenido().ejercicios[0]
        assertEquals(UltimaVezDeEjercicio(6_000, 10), primero.ultimaVez)
        assertEquals(60.0, primero.cargaSugeridaKg)
        assertEquals("Pausa abajo", primero.nota)
        assertEquals(3, primero.seriesPlanificadas)
        assertEquals(8, primero.repeticionesMin)
        assertEquals(12, primero.repeticionesMax)
        assertEquals(90, primero.descansoSegundos)
        assertNull(viewModel.contenido().ejercicios[1].ultimaVez)
    }

    @Test
    fun `las series de cada ejercicio se numeran dentro del ejercicio y llevan su RIR`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, pesoCentesimasKg = 6_000, repeticiones = 10, rir = 2, envio = EstadoEnvioSerie.ENVIADA),
                serieRegistradaDePrueba("b1", "er2", orden = 2, envio = EstadoEnvioSerie.ENVIADA),
                serieRegistradaDePrueba("a2", "er1", orden = 3, pesoCentesimasKg = 6_250, repeticiones = 9, envio = EstadoEnvioSerie.ENVIADA),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()

        val series = viewModel.contenido().ejercicios[0].series
        assertEquals(listOf(1, 2), series.map { it.numero })
        assertEquals(listOf(6_000, 6_250), series.map { it.pesoCentesimasKg })
        assertEquals(listOf(2, null), series.map { it.rir })
        assertEquals(1, viewModel.contenido().ejercicios[1].series.single().numero)
    }

    @Test
    fun `una serie pendiente muestra sin enviar recien 16 segundos despues de guardarse`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
        val viewModel = crearViewModel()
        runCurrent()
        assertEquals(MarcaDeEnvio.NINGUNA, viewModel.contenido().ejercicios[0].series.single().marca)

        advanceTimeBy(15_999)
        runCurrent()
        assertEquals(MarcaDeEnvio.NINGUNA, viewModel.contenido().ejercicios[0].series.single().marca)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(MarcaDeEnvio.SIN_ENVIAR, viewModel.contenido().ejercicios[0].series.single().marca)
    }

    @Test
    fun `si la serie se envia antes del antirrebote nunca aparece la marca`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
        val viewModel = crearViewModel()
        runCurrent()

        advanceTimeBy(12_000)
        repositorio.cambiarEnvio("a1", EstadoEnvioSerie.ENVIADA)
        advanceUntilIdle()

        assertEquals(MarcaDeEnvio.NINGUNA, viewModel.contenido().ejercicios[0].series.single().marca)
    }

    @Test
    fun `una serie rechazada dice que no se pudo enviar sin esperar`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio, envio = EstadoEnvioSerie.RECHAZADA)),
        )
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(MarcaDeEnvio.NO_SE_PUDO_ENVIAR, viewModel.contenido().ejercicios[0].series.single().marca)
    }

    @Test
    fun `tras guardar una serie se ofrece deshacerla con su numero y su ejercicio`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, envio = EstadoEnvioSerie.ENVIADA),
                serieRegistradaDePrueba("a2", "er1", orden = 2, realizadaEn = inicio),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()
        assertNull(viewModel.contenido().deshacer)

        viewModel.onSerieGuardada("a2")
        runCurrent()

        assertEquals(DeshacerDisponible("a2", "er1", "Press de banca", numero = 2), viewModel.contenido().deshacer)
    }

    @Test
    fun `deshacer borra la serie, baja el progreso y avisa que la serie se deshizo`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, envio = EstadoEnvioSerie.ENVIADA),
                serieRegistradaDePrueba("a2", "er1", orden = 2, realizadaEn = inicio),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onSerieGuardada("a2")
        runCurrent()

        viewModel.eventos.test {
            viewModel.onDeshacer()
            advanceUntilIdle()

            assertEquals(EventoDeSesion.SerieDeshecha(numero = 2), awaitItem())
            expectNoEvents()
        }
        assertEquals(listOf("a2"), repositorio.deshechas)
        assertEquals(1, viewModel.contenido().ejercicios[0].seriesHechas)
        assertNull(viewModel.contenido().deshacer)
        // La próxima serie vuelve a ser la 2: el número se reutiliza.
        assertEquals(2, viewModel.contenido().proxima?.numero)
    }

    @Test
    fun `fuera de la ventana no se borra nada y se avisa que ya no se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
        repositorio.alDeshacer = { Result.failure(ErrorDeEntrenamiento.NoSePuedeDeshacer()) }
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onSerieGuardada("a1")
        runCurrent()

        viewModel.eventos.test {
            viewModel.onDeshacer()
            advanceUntilIdle()

            assertEquals(EventoDeSesion.NoSePuedeDeshacer, awaitItem())
            expectNoEvents()
        }
        assertEquals(1, viewModel.contenido().ejercicios[0].seriesHechas)
        assertNull(viewModel.contenido().deshacer)
    }

    @Test
    fun `con varias series seguidas solo se puede deshacer la ultima`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio),
                serieRegistradaDePrueba("a2", "er1", orden = 2, realizadaEn = inicio),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onSerieGuardada("a1")
        viewModel.onSerieGuardada("a2")
        runCurrent()
        assertEquals("a2", viewModel.contenido().deshacer?.serieId)

        viewModel.onDeshacer()
        advanceUntilIdle()

        assertEquals(listOf("a2"), repositorio.deshechas)
        assertEquals(listOf("a1"), repositorio.seriesActuales().map { it.id })
    }

    @Test
    fun `un segundo toque en deshacer no vuelve a deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onSerieGuardada("a1")
        runCurrent()

        viewModel.onDeshacer()
        viewModel.onDeshacer()
        advanceUntilIdle()

        assertEquals(listOf("a1"), repositorio.deshechas)
    }

    @Test
    fun `si el aviso se cierra solo esa serie ya no se ofrece pero una mas nueva no se toca`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio),
                serieRegistradaDePrueba("a2", "er1", orden = 2, realizadaEn = inicio),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onSerieGuardada("a2")
        runCurrent()

        // El aviso de una serie anterior que se cierra tarde no saca el de la última.
        viewModel.onDeshacerDescartado("a1")
        runCurrent()
        assertEquals("a2", viewModel.contenido().deshacer?.serieId)

        viewModel.onDeshacerDescartado("a2")
        runCurrent()
        assertNull(viewModel.contenido().deshacer)
        // La serie queda guardada.
        assertEquals(2, viewModel.contenido().ejercicios[0].seriesHechas)
    }

    @Test
    fun `una serie que no esta en la sesion no se ofrece para deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onSerieGuardada("no-existe")
        runCurrent()

        assertNull(viewModel.contenido().deshacer)
        viewModel.onDeshacer()
        advanceUntilIdle()
        assertTrue(repositorio.deshechas.isEmpty())
    }

    @Test
    fun `con series sin hacer finalizar pregunta primero y seguir entrenando no finaliza`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onFinalizar()
        runCurrent()
        assertTrue(viewModel.contenido().confirmandoFinalizar)
        assertEquals(5, viewModel.contenido().seriesQueFaltan)
        assertTrue(viewModel.contenido().hayAlgunaSerie)
        assertTrue(repositorio.finalizadas.isEmpty())

        viewModel.onSeguirEntrenando()
        runCurrent()
        assertFalse(viewModel.contenido().confirmandoFinalizar)
        assertTrue(repositorio.finalizadas.isEmpty())
    }

    @Test
    fun `sin ninguna serie tambien pregunta y el cuerpo sabe que no hay series`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onFinalizar()
        runCurrent()

        assertTrue(viewModel.contenido().confirmandoFinalizar)
        assertFalse(viewModel.contenido().hayAlgunaSerie)
    }

    @Test
    fun `confirmar el dialogo finaliza una sola vez y avisa para salir`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onFinalizar()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onConfirmarFinalizar()
            viewModel.onConfirmarFinalizar()
            advanceUntilIdle()

            assertEquals(EventoDeSesion.Finalizada, awaitItem())
            expectNoEvents()
        }
        assertEquals(listOf("e1"), repositorio.finalizadas)
        assertFalse(viewModel.contenido().confirmandoFinalizar)
        assertTrue(viewModel.contenido().finalizando)
    }

    @Test
    fun `con todo hecho finaliza sin preguntar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondos)))
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("c1", "er3", orden = 1, envio = EstadoEnvioSerie.ENVIADA)))
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onFinalizar()
            advanceUntilIdle()

            assertEquals(EventoDeSesion.Finalizada, awaitItem())
        }
        assertEquals(listOf("e1"), repositorio.finalizadas)
    }

    @Test
    fun `si finalizar falla se avisa y se puede volver a intentar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondos)))
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("c1", "er3", orden = 1, envio = EstadoEnvioSerie.ENVIADA)))
        repositorio.alFinalizar = { Result.failure(ErrorDeEntrenamiento.NoSePudoGuardar()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onFinalizar()
            advanceUntilIdle()

            assertEquals(EventoDeSesion.NoSePudoFinalizar, awaitItem())
        }
        assertFalse(viewModel.contenido().finalizando)

        repositorio.alFinalizar = { Result.success(Unit) }
        viewModel.onFinalizar()
        advanceUntilIdle()
        assertEquals(2, repositorio.finalizadas.size)
    }

    @Test
    fun `una sesion ya finalizada deja los botones deshabilitados`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondos), finalizadoEn = inicio))
        val viewModel = crearViewModel()
        runCurrent()

        assertTrue(viewModel.contenido().finalizando)
    }

    @Test
    fun `el aviso de sin conexion se consulta al abrir y se actualiza cuando la pantalla vuelve a mostrarse`() =
        runTest(mainDispatcherRule.dispatcher) {
            conectividad.conectado = false
            ponerSesionConTresEjercicios()
            val viewModel = crearViewModel()
            runCurrent()
            assertTrue(viewModel.contenido().sinConexion)

            conectividad.conectado = true
            viewModel.onPantallaVisible()
            runCurrent()

            assertFalse(viewModel.contenido().sinConexion)
        }

    @Test
    fun `con un descanso corriendo la tarjeta muestra lo que queda, baja con el reloj y al terminar queda hasta omitir`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesionConTresEjercicios()
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(30), total = 90))
            val viewModel = crearViewModel()
            runCurrent()
            assertEquals(DescansoEnSesion(30, siguienteNumero = 1), viewModel.contenido().descanso)

            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(DescansoEnSesion(25, siguienteNumero = 1), viewModel.contenido().descanso)

            advanceTimeBy(25_000)
            runCurrent()
            // Al llegar a 00:00 la tarjeta no desaparece: queda en "Listo, seguí con la serie 1".
            assertEquals(DescansoEnSesion(0, siguienteNumero = 1, terminado = true), viewModel.contenido().descanso)

            descansos.omitir()
            runCurrent()
            assertNull(viewModel.contenido().descanso)
        }

    @Test
    fun `sin descanso no hay tarjeta y si se corta desaparece`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        runCurrent()
        assertNull(viewModel.contenido().descanso)

        descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90)))
        runCurrent()
        assertEquals(DescansoEnSesion(90, siguienteNumero = 1), viewModel.contenido().descanso)

        descansos.omitir()
        runCurrent()
        assertNull(viewModel.contenido().descanso)
    }

    @Test
    fun `la tarjeta dice la serie que sigue del ejercicio de la serie que abrio el descanso`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesionConTresEjercicios()
            // Se hizo una serie de aperturas (er2) con press (er1) sin empezar: sigue aperturas, serie 2.
            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", "er2", realizadaEn = inicio)))
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(60), serieId = "s1"))
            val viewModel = crearViewModel()
            runCurrent()

            assertEquals(2, viewModel.contenido().descanso?.siguienteNumero)
        }

    // Ejercicios cambiados y extra (D-96, spec 13.3)

    private val face = extraDePrueba("x1", ejercicioId = "cat-face", nombre = "Face pull")

    private val fondosEnLugarDePress = press.copy(
        origen = OrigenDeEjercicio.REEMPLAZO,
        ejercicioId = "cat-fondos",
        nombre = "Fondos en banco",
        reemplazaA = "Press de banca",
        cargaSugeridaKg = null,
        nota = null,
    )

    @Test
    fun `un reemplazo ocupa el lugar del planificado con su objetivo y sin nota ni carga sugerida`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondosEnLugarDePress, aperturas)))
            repositorio.ponerUltimaVez(
                mapOf(
                    "cat-er1" to ultimaVezDePrueba("cat-er1", 9_000 to 5),
                    "cat-fondos" to ultimaVezDePrueba("cat-fondos", 4_000 to 10),
                ),
            )
            val viewModel = crearViewModel()
            runCurrent()

            val tarjeta = viewModel.contenido().ejercicios.first()
            assertEquals("er1", tarjeta.ejercicioRutinaId)
            assertEquals(1, tarjeta.numero)
            assertEquals("Fondos en banco", tarjeta.nombre)
            assertEquals("Press de banca", tarjeta.reemplazaA)
            assertEquals(3, tarjeta.seriesPlanificadas)
            assertEquals(EstadoDeEjercicio.ACTUAL, tarjeta.estado)
            assertNull(tarjeta.cargaSugeridaKg)
            assertNull(tarjeta.nota)
            // La última vez es la del ejercicio nuevo, nunca la del original.
            assertEquals(UltimaVezDeEjercicio(4_000, 10), tarjeta.ultimaVez)
        }

    @Test
    fun `solo un ejercicio sin series se puede cambiar, con la primera desaparece y al deshacerla vuelve`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesionConTresEjercicios()
            val viewModel = crearViewModel()
            runCurrent()
            assertEquals(listOf(true, true, true), viewModel.contenido().ejercicios.map { it.puedeCambiar })

            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio)))
            runCurrent()
            assertEquals(listOf(false, true, true), viewModel.contenido().ejercicios.map { it.puedeCambiar })

            viewModel.onSerieGuardada("a1")
            runCurrent()
            viewModel.onDeshacer()
            advanceUntilIdle()
            assertEquals(listOf(true, true, true), viewModel.contenido().ejercicios.map { it.puedeCambiar })
        }

    @Test
    fun `un extra con series va despues de los del dia, sin estado y sin sumar a lo planificado`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, aperturas, face)))
            repositorio.ponerSeries(
                listOf(
                    serieDeExtra("x-a", "cat-face", orden = 1).copy(pesoCentesimasKg = 1_500, repeticiones = 12, realizadaEn = inicio),
                    serieDeExtra("x-b", "cat-face", orden = 2).copy(pesoCentesimasKg = 1_500, repeticiones = 10, realizadaEn = inicio),
                ),
            )
            repositorio.ponerUltimaVez(mapOf("cat-face" to ultimaVezDePrueba("cat-face", 1_400 to 12)))
            val viewModel = crearViewModel()
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals(listOf("Press de banca", "Aperturas"), contenido.ejercicios.map { it.nombre })
            val extra = contenido.extras.single()
            assertEquals("x1", extra.ejercicioRutinaId)
            assertEquals(3, extra.numero)
            assertEquals("Face pull", extra.nombre)
            assertEquals(90, extra.descansoSegundos)
            assertEquals(2, extra.seriesHechas)
            assertEquals(listOf(1, 2), extra.series.map { it.numero })
            assertEquals(UltimaVezDeEjercicio(1_400, 12), extra.ultimaVez)
            // Lo planificado sigue igual: las series del extra no suman ni compensan.
            assertEquals(5, contenido.seriesQueFaltan)
            assertEquals(ProximaSerie("er1", "Press de banca", numero = 1), contenido.proxima)
            assertTrue(contenido.hayAlgunaSerie)
        }

    @Test
    fun `un extra sin series todavia no existe y con todo lo planificado hecho el pie pasa a finalizar`() =
        runTest(mainDispatcherRule.dispatcher) {
            val soloFondos = ejercicioDeSesionDePrueba("er3", nombre = "Fondos", series = 1)
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(soloFondos, face)))
            val viewModel = crearViewModel()
            runCurrent()
            assertTrue(viewModel.contenido().extras.isEmpty())

            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("c1", "er3", orden = 1, envio = EstadoEnvioSerie.ENVIADA),
                    serieDeExtra("x-a", "cat-face", orden = 2, entrenamientoId = "e1"),
                ),
            )
            runCurrent()

            // El extra nunca es el ejercicio actual ni el destino del botón del pie.
            assertEquals(1, viewModel.contenido().extras.size)
            assertNull(viewModel.contenido().proxima)
            assertEquals(0, viewModel.contenido().seriesQueFaltan)
        }

    @Test
    fun `los extras se numeran a continuacion en el orden en que se hicieron`() = runTest(mainDispatcherRule.dispatcher) {
        val otro = extraDePrueba("x2", ejercicioId = "cat-otro", nombre = "Otro")
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, aperturas, face, otro)))
        repositorio.ponerSeries(
            listOf(
                serieDeExtra("a", "cat-face", orden = 1),
                serieDeExtra("b", "cat-otro", orden = 2),
            ),
        )
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(listOf("Face pull" to 3, "Otro" to 4), viewModel.contenido().extras.map { it.nombre to it.numero })
    }

    @Test
    fun `al deshacer la unica serie de un extra su tarjeta desaparece`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, face)))
        repositorio.ponerSeries(listOf(serieDeExtra("x-a", "cat-face", orden = 1).copy(realizadaEn = inicio)))
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onSerieGuardada("x-a")
        runCurrent()
        assertEquals(DeshacerDisponible("x-a", "x1", "Face pull", numero = 1), viewModel.contenido().deshacer)

        viewModel.onDeshacer()
        advanceUntilIdle()

        assertTrue(viewModel.contenido().extras.isEmpty())
    }

    @Test
    fun `la tarjeta de descanso tras un extra dice la serie planificada que falta o, sin nada pendiente, sumar otra`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, face)))
            repositorio.ponerSeries(listOf(serieDeExtra("x-a", "cat-face", orden = 1).copy(realizadaEn = inicio)))
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(60), serieId = "x-a"))
            val viewModel = crearViewModel()
            runCurrent()
            assertEquals(DescansoEnSesion(60, siguienteNumero = 1), viewModel.contenido().descanso)

            val soloFondos = ejercicioDeSesionDePrueba("er3", nombre = "Fondos", series = 1)
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(soloFondos, face)))
            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("c1", "er3", orden = 1, envio = EstadoEnvioSerie.ENVIADA),
                    serieDeExtra("x-a", "cat-face", orden = 2).copy(realizadaEn = inicio),
                ),
            )
            runCurrent()

            assertEquals(
                DescansoEnSesion(60, siguienteNumero = 2, siguienteSinTotal = true),
                viewModel.contenido().descanso,
            )
        }

    @Test
    fun `al volver del selector con un ejercicio cambiado se avisa una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesionConTresEjercicios()
        val viewModel = crearViewModel()
        runCurrent()
        assertNull(viewModel.contenido().cambiado)

        viewModel.onEjercicioCambiado("er1", "Press de banca", "Fondos en banco")
        runCurrent()
        assertEquals(EjercicioCambiado("er1", "Press de banca", "Fondos en banco"), viewModel.contenido().cambiado)

        viewModel.onCambioAtendido()
        runCurrent()
        assertNull(viewModel.contenido().cambiado)
    }
}
