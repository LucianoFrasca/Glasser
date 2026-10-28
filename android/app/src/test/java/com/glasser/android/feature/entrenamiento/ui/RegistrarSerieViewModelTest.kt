package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.EjercicioEnSesion
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.ObjetivoDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.navigation.ARGUMENTO_EJERCICIO_ID
import com.glasser.android.navigation.ARGUMENTO_EJERCICIO_RUTINA_ID
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.ESPALDA
import com.glasser.android.testutil.FakeDescansoRepository
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.PECHO
import com.glasser.android.testutil.REMO
import com.glasser.android.testutil.SerieDeExtraNuevo
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.descansoDePrueba
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.sesionDePrueba
import com.glasser.android.testutil.ultimaVezDePrueba
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class RegistrarSerieViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repositorio = FakeEntrenamientoRepository()
    private val descansos = FakeDescansoRepository()
    private val catalogo = FakeEjercicioRepository()

    private val press = ejercicioDeSesionDePrueba("er1", nombre = "Press de banca", series = 3, repeticionesMin = 8, repeticionesMax = 12, pideRir = true)

    private fun ponerSesion(ejercicio: EjercicioEnSesion = press) {
        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(ejercicio, ejercicioDeSesionDePrueba("er2"))))
    }

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel(ejercicioRutinaId: String = "er1") = RegistrarSerieViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to "e1", ARGUMENTO_EJERCICIO_RUTINA_ID to ejercicioRutinaId)),
        repositorio = repositorio,
        descansos = descansos,
        catalogo = catalogo,
    )

    /** Registrar serie de un extra nuevo: se abre con el ejercicio del catálogo, que todavía no está en la sesión. */
    private fun crearViewModelDeExtraNuevo(ejercicioId: String) = RegistrarSerieViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to "e1", ARGUMENTO_EJERCICIO_ID to ejercicioId)),
        repositorio = repositorio,
        descansos = descansos,
        catalogo = catalogo,
    )

    private fun RegistrarSerieViewModel.contenido() = uiState.value as RegistrarSerieUiState.Contenido

    @Test
    fun `mientras Room responde no hay nada que dibujar`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()

        assertEquals(RegistrarSerieUiState.Cargando, viewModel.uiState.value)
        runCurrent()
        assertTrue(viewModel.uiState.value is RegistrarSerieUiState.Contenido)
    }

    @Test
    fun `sin valores previos el peso queda vacio con foco y guardar esta deshabilitado`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals("", contenido.pesoTexto)
        assertTrue(contenido.pesoVacio)
        assertTrue(contenido.enfocarPeso)
        assertEquals("8", contenido.repeticionesTexto)
        assertNull(contenido.rir)
        assertFalse(contenido.pesoConError)
        assertFalse(contenido.puedeGuardar)
        assertEquals(1, contenido.numeroDeSerie)
        assertEquals(3, contenido.objetivo?.series)
        assertFalse(contenido.esSerieExtra)
        assertFalse(contenido.esEjercicioExtra)
    }

    @Test
    fun `la serie anterior de la sesion precarga peso, repeticiones y RIR`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        repositorio.ponerSeries(
            listOf(serieRegistradaDePrueba("a1", orden = 1, pesoCentesimasKg = 6_250, repeticiones = 9, rir = 2)),
        )
        val viewModel = crearViewModel()
        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals("62,5", contenido.pesoTexto)
        assertEquals("9", contenido.repeticionesTexto)
        assertEquals(2, contenido.rir)
        assertEquals(2, contenido.numeroDeSerie)
        assertFalse(contenido.enfocarPeso)
        assertTrue(contenido.puedeGuardar)
    }

    @Test
    fun `las series de otros ejercicios no cuentan para el numero ni para la precarga`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        repositorio.ponerSeries(listOf(serieRegistradaDePrueba("b1", "er2", orden = 1, pesoCentesimasKg = 9_000)))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(1, viewModel.contenido().numeroDeSerie)
        assertEquals("", viewModel.contenido().pesoTexto)
    }

    @Test
    fun `la ultima vez precarga la primera serie y se muestra como referencia`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        repositorio.ponerUltimaVez(mapOf("cat-er1" to ultimaVezDePrueba("cat-er1", 6_000 to 10, 5_500 to 8)))
        val viewModel = crearViewModel()
        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals("60", contenido.pesoTexto)
        assertEquals("10", contenido.repeticionesTexto)
        assertEquals(UltimaVezDeEjercicio(6_000, 10), contenido.ultimaVez)
    }

    @Test
    fun `la carga sugerida precarga el peso cuando no hay otra cosa`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion(press.copy(cargaSugeridaKg = 42.5))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals("42,5", viewModel.contenido().pesoTexto)
        assertFalse(viewModel.contenido().enfocarPeso)
    }

    @Test
    fun `con todas las series hechas la proxima es extra`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        repositorio.ponerSeries(List(3) { serieRegistradaDePrueba("a$it", orden = it + 1) })
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(4, viewModel.contenido().numeroDeSerie)
        assertTrue(viewModel.contenido().esSerieExtra)
    }

    @Test
    fun `el RIR solo se pide si el ejercicio lo pide`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion(press.copy(pideRir = false))
        val viewModel = crearViewModel()
        runCurrent()

        assertFalse(viewModel.contenido().pideRir)
    }

    @Test
    fun `un peso fuera de rango o con mas de dos decimales es un error que bloquea guardar`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        listOf("1000", "62,555", "6,2,5").forEach { texto ->
            viewModel.onPesoChange(texto)
            assertTrue("peso \"$texto\"", viewModel.contenido().pesoConError)
            assertFalse("peso \"$texto\"", viewModel.contenido().puedeGuardar)
        }
        viewModel.onPesoChange("999,99")
        assertFalse(viewModel.contenido().pesoConError)
        assertTrue(viewModel.contenido().puedeGuardar)
    }

    @Test
    fun `las repeticiones fuera de 1 a 100 son un error que bloquea guardar`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        listOf("0", "101").forEach { texto ->
            viewModel.onRepeticionesChange(texto)
            assertTrue("repeticiones \"$texto\"", viewModel.contenido().repeticionesConError)
            assertFalse("repeticiones \"$texto\"", viewModel.contenido().puedeGuardar)
        }
        viewModel.onRepeticionesChange("100")
        assertFalse(viewModel.contenido().repeticionesConError)
        assertTrue(viewModel.contenido().puedeGuardar)
    }

    @Test
    fun `las repeticiones vacias no son un error, bloquean guardar y piden cargarlas`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onPesoChange("60")
        viewModel.onRepeticionesChange("")

        val contenido = viewModel.contenido()
        assertFalse(contenido.repeticionesConError)
        assertTrue(contenido.faltanRepeticiones)
        assertFalse(contenido.puedeGuardar)
    }

    @Test
    fun `lo que no es un numero se conserva en el campo y se marca como error`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onPesoChange("6a2,5kg")
        viewModel.onRepeticionesChange("1x2")

        // El campo muestra lo mismo que el ViewModel: nada se descarta en silencio.
        assertEquals("6a2,5kg", viewModel.contenido().pesoTexto)
        assertEquals("1x2", viewModel.contenido().repeticionesTexto)
        assertTrue(viewModel.contenido().pesoConError)
        assertTrue(viewModel.contenido().repeticionesConError)
        assertFalse(viewModel.contenido().puedeGuardar)
    }

    @Test
    fun `los steppers escriben el valor con coma decimal`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onPesoPaso(250)
        assertEquals("2,5", viewModel.contenido().pesoTexto)
        viewModel.onPesoPaso(6_250)
        assertEquals("62,5", viewModel.contenido().pesoTexto)
        viewModel.onRepeticionesPaso(9)
        assertEquals("9", viewModel.contenido().repeticionesTexto)
    }

    @Test
    fun `con las repeticiones vacias el stepper parte de uno menos que el minimo y el mas carga el minimo`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            val viewModel = crearViewModel()
            runCurrent()

            viewModel.onRepeticionesChange("")
            val vacio = viewModel.contenido()
            assertNull(vacio.repeticiones)
            assertEquals(7, vacio.repeticionesDelStepper)

            // El "+" suma 1 a ese punto de partida: carga el mínimo del rango.
            viewModel.onRepeticionesPaso(vacio.repeticionesDelStepper + 1)
            assertEquals("8", viewModel.contenido().repeticionesTexto)
            assertEquals(8, viewModel.contenido().repeticionesDelStepper)
        }

    @Test
    fun `sin un rango que empiece despues de 1 el stepper vacio carga 1`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion(ejercicioDeSesionDePrueba("er1", repeticionesMin = 1, repeticionesMax = 1))
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onRepeticionesChange("")
        assertEquals(0, viewModel.contenido().repeticionesDelStepper)
        viewModel.onRepeticionesPaso(viewModel.contenido().repeticionesDelStepper + 1)
        assertEquals("1", viewModel.contenido().repeticionesTexto)
    }

    @Test
    fun `un texto que no es un numero tambien cuenta como repeticiones vacias para el stepper`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            val viewModel = crearViewModel()
            runCurrent()

            viewModel.onRepeticionesChange("x")

            assertNull(viewModel.contenido().repeticiones)
            assertEquals(7, viewModel.contenido().repeticionesDelStepper)
        }

    @Test
    fun `con repeticiones cargadas el stepper parte de ellas`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onRepeticionesChange("10")

        assertEquals(10, viewModel.contenido().repeticionesDelStepper)
    }

    @Test
    fun `con el peso vacio el mas del stepper carga el primer paso de 2,5 kilos`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        assertTrue(viewModel.contenido().pesoVacio)

        viewModel.onPesoPaso(250)

        assertEquals("2,5", viewModel.contenido().pesoTexto)
        assertFalse(viewModel.contenido().pesoVacio)
    }

    @Test
    fun `elegir el RIR elegido otra vez lo saca y no hay un RIR fuera de rango`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onRirChange(3)
        assertEquals(3, viewModel.contenido().rir)
        viewModel.onRirChange(1)
        assertEquals(1, viewModel.contenido().rir)
        viewModel.onRirChange(1)
        assertNull(viewModel.contenido().rir)
        viewModel.onRirChange(6)
        assertNull(viewModel.contenido().rir)
    }

    @Test
    fun `guardar escribe la serie con el peso en centesimas y avisa el id`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("62,5")
        viewModel.onRepeticionesChange("9")
        viewModel.onRirChange(2)

        viewModel.serieGuardada.test {
            viewModel.onGuardar()
            advanceUntilIdle()

            assertEquals(SerieGuardada("serie-1", conDescanso = false), awaitItem())
            expectNoEvents()
        }
        assertEquals(listOf("e1" to NuevaSerie("er1", 6_250, 9, 2)), repositorio.registradas)
    }

    @Test
    fun `el RIR no bloquea guardar y se guarda sin RIR`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        assertTrue(viewModel.contenido().pideRir)
        assertTrue(viewModel.contenido().puedeGuardar)
        viewModel.onGuardar()
        advanceUntilIdle()

        assertNull(repositorio.registradas.single().second.rir)
    }

    @Test
    fun `el peso cero escrito por el alumno es valido`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("0")
        viewModel.onGuardar()
        advanceUntilIdle()

        assertEquals(0, repositorio.registradas.single().second.pesoCentesimasKg)
    }

    @Test
    fun `sin peso no se guarda nada`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onGuardar()
        advanceUntilIdle()

        assertTrue(repositorio.registradas.isEmpty())
    }

    @Test
    fun `un segundo toque mientras se guarda no duplica la serie`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val respuesta = CompletableDeferred<Result<String>>()
        repositorio.alRegistrarSerie = { _, _ -> respuesta.await() }
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        viewModel.onGuardar()
        viewModel.onGuardar()
        runCurrent()
        // Lo que se toca con el guardado en marcha no cambia lo que se está guardando.
        viewModel.onPesoChange("99")
        viewModel.onGuardar()

        assertTrue(viewModel.contenido().guardando)
        assertFalse(viewModel.contenido().puedeGuardar)
        assertEquals("60", viewModel.contenido().pesoTexto)

        respuesta.complete(Result.success("serie-x"))
        advanceUntilIdle()

        assertEquals(1, repositorio.registradas.size)
    }

    @Test
    fun `si no se puede escribir se muestra el error sin perder los valores y se puede reintentar`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            repositorio.alRegistrarSerie = { _, _ -> Result.failure(ErrorDeEntrenamiento.NoSePudoGuardar()) }
            val viewModel = crearViewModel()
            runCurrent()
            viewModel.onPesoChange("62,5")
            viewModel.onRepeticionesChange("9")
            viewModel.onRirChange(1)

            viewModel.serieGuardada.test {
                viewModel.onGuardar()
                advanceUntilIdle()

                expectNoEvents()
            }
            val conError = viewModel.contenido()
            assertTrue(conError.errorAlGuardar)
            assertFalse(conError.guardando)
            assertEquals("62,5", conError.pesoTexto)
            assertEquals("9", conError.repeticionesTexto)
            assertEquals(1, conError.rir)
            assertTrue(conError.puedeGuardar)

            repositorio.alRegistrarSerie = { _, _ -> Result.success("serie-ok") }
            viewModel.serieGuardada.test {
                viewModel.onGuardar()
                advanceUntilIdle()

                assertEquals(SerieGuardada("serie-ok", conDescanso = false), awaitItem())
            }
            assertEquals(2, repositorio.registradas.size)
        }

    @Test
    fun `cualquier otro fallo del repositorio tambien deja los valores y el aviso`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        listOf(ErrorDeEntrenamiento.LimiteDeSeries(), ErrorDeEntrenamiento.EntrenamientoFinalizado()).forEach { error ->
            repositorio.alRegistrarSerie = { _, _ -> Result.failure(error) }
            viewModel.onGuardar()
            advanceUntilIdle()

            assertTrue(viewModel.contenido().errorAlGuardar)
            assertEquals("60", viewModel.contenido().pesoTexto)
        }
    }

    @Test
    fun `una sesion inexistente, terminada o sin ese ejercicio no se puede abrir`() = runTest(mainDispatcherRule.dispatcher) {
        val sinSesion = crearViewModel()
        runCurrent()
        assertEquals(RegistrarSerieUiState.NoDisponible, sinSesion.uiState.value)

        repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press), finalizadoEn = Instant.parse("2026-10-26T19:00:00Z")))
        val terminada = crearViewModel()
        runCurrent()
        assertEquals(RegistrarSerieUiState.NoDisponible, terminada.uiState.value)

        ponerSesion()
        val otroEjercicio = crearViewModel(ejercicioRutinaId = "er-que-no-esta")
        runCurrent()
        assertEquals(RegistrarSerieUiState.NoDisponible, otroEjercicio.uiState.value)
    }

    @Test
    fun `una serie rechazada ya hecha cuenta para el numero de la proxima`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        repositorio.ponerSeries(
            listOf(serieRegistradaDePrueba("a1", orden = 1, envio = EstadoEnvioSerie.RECHAZADA)),
        )
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(2, viewModel.contenido().numeroDeSerie)
    }

    @Test
    fun `si la serie abre un descanso lo avisa para ir al cronometro`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        descansos.alIniciar = { Result.success(descansoDePrueba(finEn = Instant.parse("2026-10-26T18:01:30Z"), serieId = it)) }
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        viewModel.serieGuardada.test {
            viewModel.onGuardar()
            advanceUntilIdle()

            assertEquals(SerieGuardada("serie-1", conDescanso = true), awaitItem())
        }
        assertEquals(listOf("serie-1"), descansos.iniciadas)
    }

    @Test
    fun `si el descanso no se pudo abrir la serie queda guardada y se vuelve a la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        descansos.alIniciar = { Result.failure(IllegalStateException()) }
        val viewModel = crearViewModel()
        runCurrent()
        viewModel.onPesoChange("60")

        viewModel.serieGuardada.test {
            viewModel.onGuardar()
            advanceUntilIdle()

            assertEquals(SerieGuardada("serie-1", conDescanso = false), awaitItem())
        }
        assertEquals(1, repositorio.registradas.size)
    }

    // Reemplazo y extra (D-96, spec 13.4 y 13.7)

    private val fondos = press.copy(
        origen = OrigenDeEjercicio.REEMPLAZO,
        ejercicioId = "cat-fondos",
        nombre = "Fondos en banco",
        reemplazaA = "Press de banca plano",
        cargaSugeridaKg = null,
        nota = null,
    )

    @Test
    fun `un reemplazo muestra su objetivo heredado, a quien reemplaza y no hereda nota ni carga`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion(fondos)
            val viewModel = crearViewModel()
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals("Fondos en banco", contenido.ejercicioNombre)
            assertEquals(OrigenDeEjercicio.REEMPLAZO, contenido.origen)
            assertEquals("Press de banca plano", contenido.reemplazaA)
            assertEquals(ObjetivoDeEjercicio(series = 3, repeticionesMin = 8, repeticionesMax = 12), contenido.objetivo)
            assertNull(contenido.nota)
            assertTrue(contenido.pideRir)
            assertFalse(contenido.esEjercicioExtra)
            // Sin historial del ejercicio nuevo: peso vacío y el mínimo del rango heredado.
            assertEquals("", contenido.pesoTexto)
            assertEquals("8", contenido.repeticionesTexto)
        }

    @Test
    fun `la ultima vez y la precarga de un reemplazo salen del ejercicio nuevo y nunca del original`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion(fondos)
            repositorio.ponerUltimaVez(
                mapOf(
                    "cat-er1" to ultimaVezDePrueba("cat-er1", 9_000 to 5),
                    "cat-fondos" to ultimaVezDePrueba("cat-fondos", 4_000 to 10),
                ),
            )
            val viewModel = crearViewModel()
            runCurrent()

            val contenido = viewModel.contenido()
            assertEquals(UltimaVezDeEjercicio(4_000, 10), contenido.ultimaVez)
            assertEquals("40", contenido.pesoTexto)
            assertEquals("10", contenido.repeticionesTexto)
        }

    @Test
    fun `un extra que ya tiene series no tiene objetivo, sigue de la serie anterior y no pide RIR`() =
        runTest(mainDispatcherRule.dispatcher) {
            val extra = extraDePrueba("x1", ejercicioId = "cat-face", nombre = "Face pull")
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, extra)))
            repositorio.ponerSeries(listOf(serieDeExtra("s1", "cat-face").copy(pesoCentesimasKg = 1_500, repeticiones = 12)))
            val viewModel = crearViewModel(ejercicioRutinaId = "x1")
            runCurrent()

            val contenido = viewModel.contenido()
            assertTrue(contenido.esEjercicioExtra)
            assertNull(contenido.objetivo)
            assertFalse(contenido.esSerieExtra)
            assertEquals(2, contenido.numeroDeSerie)
            assertEquals("15", contenido.pesoTexto)
            assertEquals("12", contenido.repeticionesTexto)
            assertFalse(contenido.pideRir)
            assertTrue(contenido.puedeGuardar)
        }

    @Test
    fun `un extra sin historial arranca con peso y repeticiones vacios y guardar se habilita al cargar ambos`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            ponerSesion()
            val viewModel = crearViewModelDeExtraNuevo(REMO.id)
            runCurrent()

            val vacio = viewModel.contenido()
            assertEquals("Remo con barra", vacio.ejercicioNombre)
            assertEquals("", vacio.pesoTexto)
            assertEquals("", vacio.repeticionesTexto)
            assertTrue(vacio.enfocarPeso)
            assertNull(vacio.objetivo)
            assertEquals(1, vacio.numeroDeSerie)
            assertNull(vacio.ultimaVez)
            assertFalse(vacio.puedeGuardar)
            // Desde vacío, el "+" de repeticiones carga 1.
            assertEquals(0, vacio.repeticionesDelStepper)

            viewModel.onPesoChange("40")
            assertTrue(viewModel.contenido().faltanRepeticiones)
            assertFalse(viewModel.contenido().puedeGuardar)
            viewModel.onRepeticionesPaso(viewModel.contenido().repeticionesDelStepper + 1)
            assertEquals("1", viewModel.contenido().repeticionesTexto)
            assertTrue(viewModel.contenido().puedeGuardar)
        }

    @Test
    fun `un extra con historial precarga la misma serie de la ultima vez`() = runTest(mainDispatcherRule.dispatcher) {
        catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
        ponerSesion()
        repositorio.ponerUltimaVez(mapOf(REMO.id to ultimaVezDePrueba(REMO.id, 5_000 to 12, 5_500 to 10)))
        val viewModel = crearViewModelDeExtraNuevo(REMO.id)
        runCurrent()

        val contenido = viewModel.contenido()
        assertEquals(UltimaVezDeEjercicio(5_000, 12), contenido.ultimaVez)
        assertEquals("50", contenido.pesoTexto)
        assertEquals("12", contenido.repeticionesTexto)
        assertFalse(contenido.enfocarPeso)
    }

    @Test
    fun `un extra nuevo no existe hasta guardar su primera serie y entonces se crea junto con la serie`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            ponerSesion()
            val viewModel = crearViewModelDeExtraNuevo(REMO.id)
            runCurrent()
            viewModel.onPesoChange("40")
            viewModel.onRepeticionesChange("12")

            // Salir sin guardar no deja nada.
            assertTrue(repositorio.extrasNuevos.isEmpty())
            assertTrue(repositorio.registradas.isEmpty())

            viewModel.serieGuardada.test {
                viewModel.onGuardar()
                advanceUntilIdle()

                assertEquals(SerieGuardada("serie-1", conDescanso = false), awaitItem())
            }
            // Una sola escritura crea el extra y registra la serie (D-100).
            assertEquals(listOf(SerieDeExtraNuevo("e1", REMO.id, 4_000, 12, null)), repositorio.extrasNuevos)
            assertTrue(repositorio.registradas.isEmpty())
        }

    @Test
    fun `si falla guardar el extra nuevo se muestra el error sin perder los valores y reintentar lo pide entero`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            ponerSesion()
            val real = repositorio.alRegistrarSerieDeExtraNuevo
            repositorio.alRegistrarSerieDeExtraNuevo = { Result.failure(ErrorDeEntrenamiento.NoSePudoGuardar()) }
            val viewModel = crearViewModelDeExtraNuevo(REMO.id)
            runCurrent()
            viewModel.onPesoChange("40")
            viewModel.onRepeticionesChange("12")

            viewModel.onGuardar()
            advanceUntilIdle()

            assertTrue(viewModel.contenido().errorAlGuardar)
            assertFalse(viewModel.contenido().guardando)
            assertEquals("40", viewModel.contenido().pesoTexto)

            // Como la escritura falló entera, no hay un extra a medias que reutilizar: se vuelve a pedir igual.
            repositorio.alRegistrarSerieDeExtraNuevo = real
            viewModel.serieGuardada.test {
                viewModel.onGuardar()
                advanceUntilIdle()

                assertEquals(SerieGuardada("serie-1", conDescanso = false), awaitItem())
            }
            assertEquals(List(2) { SerieDeExtraNuevo("e1", REMO.id, 4_000, 12, null) }, repositorio.extrasNuevos)
            assertTrue(repositorio.registradas.isEmpty())
        }

    @Test
    fun `si el ejercicio del catalogo ya es un extra de la sesion la serie va a ese extra`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(press, extraDePrueba("x1", REMO.id))))
            val viewModel = crearViewModelDeExtraNuevo(REMO.id)
            runCurrent()
            viewModel.onPesoChange("40")
            viewModel.onRepeticionesChange("12")

            viewModel.onGuardar()
            advanceUntilIdle()

            assertTrue(repositorio.extrasNuevos.isEmpty())
            assertEquals("x1", repositorio.registradas.single().second.ejercicioEnSesionId)
        }

    @Test
    fun `el extra nuevo toma su nombre del catalogo por id, sin recorrer la busqueda`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            ponerSesion()
            val viewModel = crearViewModelDeExtraNuevo(REMO.id)
            runCurrent()

            assertEquals(REMO.nombre, viewModel.contenido().ejercicioNombre)
            assertTrue(catalogo.textosBuscados.isEmpty())
        }

    @Test
    fun `un extra nuevo de un ejercicio que ya es planificado o que no esta en el catalogo no se puede abrir`() =
        runTest(mainDispatcherRule.dispatcher) {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(APERTURAS, REMO))
            repositorio.ponerSesion(sesionDePrueba(ejercicios = listOf(ejercicioDeSesionDePrueba("er1", ejercicioId = REMO.id))))

            val yaPlanificado = crearViewModelDeExtraNuevo(REMO.id)
            val sinCatalogo = crearViewModelDeExtraNuevo("e-que-no-existe")
            runCurrent()

            assertEquals(RegistrarSerieUiState.NoDisponible, yaPlanificado.uiState.value)
            assertEquals(RegistrarSerieUiState.NoDisponible, sinCatalogo.uiState.value)
        }
}
