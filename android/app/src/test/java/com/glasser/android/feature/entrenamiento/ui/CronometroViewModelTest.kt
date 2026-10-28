package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.Event
import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import com.glasser.android.testutil.FakeDescansoRepository
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.descansoDePrueba
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.sesionDePrueba
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CronometroViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val inicio = Instant.parse("2026-10-26T18:00:00Z")

    // El reloj sigue al tiempo virtual del test: así la cuenta atrás se prueba sin esperar.
    private fun ahora(): Instant = inicio.plusMillis(mainDispatcherRule.dispatcher.scheduler.currentTime)

    private val repositorio = FakeEntrenamientoRepository(ahora = { inicio })
    private val descansos = FakeDescansoRepository(ahora = ::ahora)

    private val press = ejercicioDeSesionDePrueba("er1", nombre = "Press de banca", series = 3, descansoSegundos = 90)
    private val remo = ejercicioDeSesionDePrueba("er2", nombre = "Remo", series = 2)

    /** Una serie de press recién guardada (en [inicio]) y un descanso de [total] s que la tiene como origen. */
    private fun ponerDescanso(total: Long = 90, hechas: Int = 1) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, remo)))
        repositorio.ponerSeries(
            List(hechas) { indice ->
                serieRegistradaDePrueba(
                    id = "s${indice + 1}",
                    ejercicioRutinaId = "er1",
                    orden = indice + 1,
                    pesoCentesimasKg = 6_250,
                    repeticiones = 9,
                    rir = 2,
                    realizadaEn = inicio,
                )
            },
        )
        descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(total), total = total, serieId = "s$hechas"))
    }

    private fun crearViewModel() = CronometroViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to "e1")),
        descansos = descansos,
        repositorio = repositorio,
        reloj = ::ahora,
    )

    private fun CronometroViewModel.contenido() = uiState.value as CronometroUiState.Contenido

    /** Mantiene suscripto el estado, como la pantalla: sin suscriptores el tic no corre. */
    private fun TestScope.suscribir(viewModel: CronometroViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
    }

    @Test
    fun `muestra la serie registrada, el tiempo y la serie que sigue`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        assertEquals(CronometroUiState.Cargando, viewModel.uiState.value)
        suscribir(viewModel)
        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals(SerieRegistradaEnDescanso(1, "Press de banca", 6_250, 9, 2), contenido.serie)
        assertEquals(FaseDeDescanso.CORRIENDO, contenido.fase)
        assertEquals(90, contenido.restanteSegundos)
        assertEquals(90, contenido.totalSegundos)
        assertEquals(0f, contenido.progreso, 0.001f)
        assertTrue(contenido.puedeSumar30s)
        assertEquals(SiguienteDelCronometro("er1", "Press de banca", numero = 2, de = 3, cambiaDeEjercicio = false), contenido.siguiente)
    }

    @Test
    fun `si la serie siguiente es de otro ejercicio lo dice`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(ejercicioDeSesionDePrueba("er1", series = 1), remo)))
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", "er1", realizadaEn = inicio)))
        descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90)))
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        assertEquals(
            SiguienteDelCronometro("er2", "Remo", numero = 1, de = 2, cambiaDeEjercicio = true),
            viewModel.contenido().siguiente,
        )
    }

    @Test
    fun `el numero baja una vez por segundo siguiendo el reloj`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(60, viewModel.contenido().restanteSegundos)
        assertEquals(1f / 3f, viewModel.contenido().progreso, 0.001f)

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(59, viewModel.contenido().restanteSegundos)
    }

    @Test
    fun `con 10 segundos o menos pasa a por terminar y al llegar a cero a terminado`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 30)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()
        assertEquals(FaseDeDescanso.CORRIENDO, viewModel.contenido().fase)

        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(FaseDeDescanso.POR_TERMINAR, viewModel.contenido().fase)
        assertEquals(10, viewModel.contenido().restanteSegundos)

        advanceTimeBy(10_000)
        runCurrent()
        val terminado = viewModel.contenido()
        assertEquals(FaseDeDescanso.TERMINADO, terminado.fase)
        assertEquals(0, terminado.restanteSegundos)
        assertEquals(1f, terminado.progreso, 0.001f)
    }

    @Test
    fun `avisa con haptica una sola vez cuando termina en vivo`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 30)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            advanceTimeBy(29_000)
            runCurrent()
            expectNoEvents()

            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(EventoDeCronometro.TerminoEnVivo, awaitItem())

            advanceTimeBy(60_000)
            runCurrent()
            expectNoEvents()
        }
    }

    @Test
    fun `al abrir con el descanso ya terminado no hay haptica ni aviso de nuevo`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 30)
        advanceTimeBy(45_000)
        val viewModel = crearViewModel()
        suscribir(viewModel)

        viewModel.eventos.test {
            viewModel.onPantallaVisible()
            runCurrent()

            assertEquals(FaseDeDescanso.TERMINADO, viewModel.contenido().fase)
            assertEquals(0, viewModel.contenido().restanteSegundos)
            expectNoEvents()
        }
        assertEquals(1, descansos.reabiertas)
    }

    @Test
    fun `sumar 30 segundos corre el fin y desde terminado vuelve a correr`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 30)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.onSumar30s()
        runCurrent()
        assertEquals(60, viewModel.contenido().restanteSegundos)
        assertEquals(60, viewModel.contenido().totalSegundos)

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(FaseDeDescanso.TERMINADO, viewModel.contenido().fase)

        viewModel.onSumar30s()
        runCurrent()
        assertEquals(FaseDeDescanso.CORRIENDO, viewModel.contenido().fase)
        assertEquals(30, viewModel.contenido().restanteSegundos)
        assertEquals(90, viewModel.contenido().totalSegundos)
    }

    @Test
    fun `con 9 minutos y medio o mas sumar 30 segundos queda deshabilitado`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 600)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()
        assertFalse(viewModel.contenido().puedeSumar30s)

        viewModel.onSumar30s()
        runCurrent()
        assertEquals(600, viewModel.contenido().restanteSegundos)

        advanceTimeBy(31_000)
        runCurrent()
        assertEquals(569, viewModel.contenido().restanteSegundos)
        assertTrue(viewModel.contenido().puedeSumar30s)
    }

    @Test
    fun `el siguiente es del ejercicio de la serie que abrio el descanso si sigue incompleto`() =
        runTest(mainDispatcherRule.dispatcher) {
            // Hay un ejercicio anterior sin empezar, pero la serie recién hecha es de press, que sigue incompleto.
            val anterior = ejercicioDeSesionDePrueba("er0", nombre = "Sentadilla", series = 2)
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(anterior, press)))
            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", "er1", realizadaEn = inicio)))
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90), serieId = "s1"))
            val viewModel = crearViewModel()
            suscribir(viewModel)
            runCurrent()

            assertEquals(
                SiguienteDelCronometro("er1", "Press de banca", numero = 2, de = 3, cambiaDeEjercicio = false),
                viewModel.contenido().siguiente,
            )
        }

    @Test
    fun `al irse por una accion propia se queda el ultimo contenido y no pasa por cargando`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerDescanso()
            val viewModel = crearViewModel()
            suscribir(viewModel)
            runCurrent()

            viewModel.uiState.test {
                assertTrue(awaitItem() is CronometroUiState.Contenido)

                viewModel.onOmitir()
                runCurrent()

                val estados = cancelAndConsumeRemainingEvents().filterIsInstance<Event.Item<CronometroUiState>>().map { it.value }
                assertTrue(estados.none { it === CronometroUiState.Cargando })
            }
            assertTrue(viewModel.uiState.value is CronometroUiState.Contenido)
        }

    @Test
    fun `omitir corta el descanso y vuelve a la sesion una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onOmitir()
            viewModel.onOmitir()
            runCurrent()

            assertEquals(EventoDeCronometro.Volver, awaitItem())
            expectNoEvents()
        }
        assertEquals(1, descansos.omitidas)
    }

    @Test
    fun `registrar serie corta el descanso y abre la serie que sigue`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onRegistrarSerie()
            runCurrent()

            assertEquals(EventoDeCronometro.AbrirRegistrarSerie("er1"), awaitItem())
            expectNoEvents()
        }
        assertEquals(1, descansos.omitidas)
    }

    @Test
    fun `sin descanso la pantalla se va`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, remo)))
        val viewModel = crearViewModel()
        suscribir(viewModel)

        viewModel.eventos.test {
            runCurrent()
            assertEquals(EventoDeCronometro.Volver, awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `si algo corta el descanso mientras se ve la pantalla se va`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            descansos.poner(null)
            runCurrent()

            assertEquals(EventoDeCronometro.Volver, awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `ofrece deshacer los 10 segundos reales de la serie y despues no`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()
        assertEquals(DeshacerDisponible("s1", "er1", "Press de banca", numero = 1), viewModel.contenido().deshacer)

        advanceTimeBy(9_000)
        runCurrent()
        assertEquals("s1", viewModel.contenido().deshacer?.serieId)

        advanceTimeBy(1_000)
        runCurrent()
        assertNull(viewModel.contenido().deshacer)
    }

    @Test
    fun `no ofrece deshacer una serie que ya paso su ventana aunque el descanso siga`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        advanceTimeBy(25_000)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        assertNull(viewModel.contenido().deshacer)
        assertEquals(65, viewModel.contenido().restanteSegundos)
    }

    @Test
    fun `la ventana de deshacer se cierra aunque el descanso ya haya terminado`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso(total = 4)
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(FaseDeDescanso.TERMINADO, viewModel.contenido().fase)
        assertEquals("s1", viewModel.contenido().deshacer?.serieId)

        advanceTimeBy(5_000)
        runCurrent()
        assertNull(viewModel.contenido().deshacer)
    }

    @Test
    fun `deshacer borra la serie, corta el descanso y vuelve a la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        repositorio.alDeshacer = {
            descansos.poner(null)
            repositorio.ponerSeries(emptyList())
            Result.success(Unit)
        }
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onDeshacer()
            viewModel.onDeshacer()
            runCurrent()

            assertEquals(EventoDeCronometro.SerieDeshecha(1), awaitItem())
            expectNoEvents()
        }
        assertEquals(listOf("s1"), repositorio.deshechas)
    }

    @Test
    fun `si ya no se puede deshacer avisa, retira la oferta y el descanso sigue`() = runTest(mainDispatcherRule.dispatcher) {
        ponerDescanso()
        repositorio.alDeshacer = { Result.failure(ErrorDeEntrenamiento.NoSePuedeDeshacer()) }
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onDeshacer()
            runCurrent()

            assertEquals(EventoDeCronometro.NoSePuedeDeshacer, awaitItem())
            expectNoEvents()
        }
        assertNull(viewModel.contenido().deshacer)
        assertEquals(90, viewModel.contenido().restanteSegundos)
    }

    // Ejercicios cambiados y extra (D-96, spec 13.5)

    private val face = extraDePrueba("x1", ejercicioId = "cat-face", nombre = "Face pull")

    @Test
    fun `tras una serie de un extra con planificados pendientes el siguiente es el primer incompleto`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, remo, face)))
            repositorio.ponerSeries(listOf(serieDeExtra("s1", "cat-face").copy(realizadaEn = inicio)))
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90), serieId = "s1"))
            val viewModel = crearViewModel()
            suscribir(viewModel)
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals(SerieRegistradaEnDescanso(1, "Face pull", 6_000, 10, null), contenido.serie)
            assertEquals(
                SiguienteDelCronometro("er1", "Press de banca", numero = 1, de = 3, cambiaDeEjercicio = true),
                contenido.siguiente,
            )
            assertFalse(contenido.siguiente.sinTotal)
        }

    @Test
    fun `tras una serie de un extra sin nada pendiente el siguiente es otra serie del extra sin total`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(ejercicioDeSesionDePrueba("er1", series = 1), face)))
            repositorio.ponerSeries(
                listOf(
                    serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio),
                    serieDeExtra("s2", "cat-face", orden = 2).copy(realizadaEn = inicio),
                ),
            )
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90), serieId = "s2"))
            val viewModel = crearViewModel()
            suscribir(viewModel)
            runCurrent()

            val siguiente = viewModel.contenido().siguiente
            assertEquals(SiguienteDelCronometro("x1", "Face pull", numero = 2, de = null, cambiaDeEjercicio = false), siguiente)
            assertTrue(siguiente.sinTotal)
        }

    @Test
    fun `desde ese cronometro registrar serie abre Registrar serie del extra`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(ejercicioDeSesionDePrueba("er1", series = 1), face)))
        repositorio.ponerSeries(
            listOf(
                serieRegistradaDePrueba("a1", "er1", orden = 1, realizadaEn = inicio),
                serieDeExtra("s2", "cat-face", orden = 2).copy(realizadaEn = inicio),
            ),
        )
        descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90), serieId = "s2"))
        val viewModel = crearViewModel()
        suscribir(viewModel)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onRegistrarSerie()
            runCurrent()

            assertEquals(EventoDeCronometro.AbrirRegistrarSerie("x1"), awaitItem())
        }
    }

    @Test
    fun `tras una serie de un reemplazo al que le faltan series el siguiente es su proxima serie con el nombre nuevo`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fondos = press.copy(
                origen = OrigenDeEjercicio.REEMPLAZO,
                ejercicioId = "cat-fondos",
                nombre = "Fondos en banco",
                reemplazaA = "Press de banca",
            )
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(fondos, remo)))
            repositorio.ponerSeries(listOf(serieRegistradaDePrueba("s1", "er1", realizadaEn = inicio).copy(ejercicioId = "cat-fondos")))
            descansos.poner(descansoDePrueba(finEn = inicio.plusSeconds(90), serieId = "s1"))
            val viewModel = crearViewModel()
            suscribir(viewModel)
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals("Fondos en banco", contenido.serie.ejercicioNombre)
            assertEquals(
                SiguienteDelCronometro("er1", "Fondos en banco", numero = 2, de = 3, cambiaDeEjercicio = false),
                contenido.siguiente,
            )
        }
}
