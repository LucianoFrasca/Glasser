package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.ESPALDA
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.PECHO
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.REMO
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.sesionDePrueba
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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

/** Selector de ejercicios del alumno: cambiar uno planificado o sumar un extra (spec §13.2). */
@OptIn(ExperimentalCoroutinesApi::class)
class SelectorDeEjercicioViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val entrenamientos = FakeEntrenamientoRepository()
    private val catalogo = FakeEjercicioRepository()
    private val conectividad = FakeConectividad()

    // El ejercicio planificado er1 es el press de banca del catálogo, del grupo Pecho.
    private val press = ejercicioDeSesionDePrueba("er1", ejercicioId = PRESS_BANCA.id, nombre = PRESS_BANCA.nombre)
    private val remoPlanificado = ejercicioDeSesionDePrueba("er2", ejercicioId = REMO.id, nombre = REMO.nombre)

    private fun ponerCatalogo() = catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(PRESS_BANCA, APERTURAS, REMO))

    private fun ponerSesion() = entrenamientos.ponerSesion(sesionDePrueba(ejercicios = listOf(press, remoPlanificado)))

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel() = SelectorDeEjercicioViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ARGUMENTO_ENTRENAMIENTO_ID to "e1")),
        entrenamientos = entrenamientos,
        catalogo = catalogo,
        conectividad = conectividad,
    )

    private fun SelectorDeEjercicioViewModel.contenido() = uiState.value

    /** Mantiene suscripto el estado, como la pantalla: sin suscriptores no se calcula. */
    private fun TestScope.suscribir(viewModel: SelectorDeEjercicioViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
    }

    private fun SelectorDeEjercicioViewModel.nombres() = contenido().ejercicios.orEmpty().map { it.nombre }

    @Test
    fun `al cambiar el grupo del ejercicio original viene elegido y Todos lo amplia`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)

        viewModel.abrir(ModoDelSelector.Cambiar("er1"))
        runCurrent()

        val estado = viewModel.contenido()
        assertEquals(VistaDelSelector.Lista, estado.vista)
        assertEquals(PRESS_BANCA.nombre, estado.ejercicioACambiar)
        assertEquals(PECHO.id, estado.grupoSeleccionadoId)
        assertEquals(listOf(APERTURAS.nombre, PRESS_BANCA.nombre), viewModel.nombres())

        viewModel.onGrupoChange(null)
        runCurrent()

        assertNull(viewModel.contenido().grupoSeleccionadoId)
        assertEquals(3, viewModel.contenido().ejercicios?.size)
    }

    @Test
    fun `al agregar arranca en Todos y no dice que se cambia nada`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)

        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()

        val estado = viewModel.contenido()
        assertNull(estado.ejercicioACambiar)
        assertNull(estado.grupoSeleccionadoId)
        assertEquals(3, estado.ejercicios?.size)
        assertEquals(listOf(PECHO, ESPALDA), estado.grupos)
    }

    @Test
    fun `un ejercicio que ya esta en el entrenamiento no se puede elegir, tambien el que se esta cambiando`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerCatalogo()
            ponerSesion()
            val viewModel = crearViewModel()
            suscribir(viewModel)
            viewModel.abrir(ModoDelSelector.Cambiar("er1"))
            runCurrent()
            assertEquals(setOf(PRESS_BANCA.id, REMO.id), viewModel.contenido().idsEnLaSesion)

            viewModel.eventos.test {
                viewModel.onEjercicioElegido(PRESS_BANCA)
                viewModel.onEjercicioElegido(REMO)
                advanceUntilIdle()

                expectNoEvents()
            }
        }

    @Test
    fun `elegir un ejercicio al cambiar escribe el reemplazo y avisa con los dos nombres`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val pedidos = mutableListOf<Triple<String, String, String>>()
        entrenamientos.alReemplazar = { entrenamientoId, ejercicioRutinaId, ejercicioId ->
            pedidos += Triple(entrenamientoId, ejercicioRutinaId, ejercicioId)
            Result.success(Unit)
        }
        val viewModel = crearViewModel()
        suscribir(viewModel)
        viewModel.abrir(ModoDelSelector.Cambiar("er1"))
        runCurrent()

        viewModel.eventos.test {
            viewModel.onEjercicioElegido(APERTURAS)
            advanceUntilIdle()

            assertEquals(EventoDelSelector.Cambiado("er1", PRESS_BANCA.nombre, APERTURAS.nombre), awaitItem())
            expectNoEvents()
        }
        assertEquals(listOf(Triple("e1", "er1", APERTURAS.id)), pedidos)
    }

    @Test
    fun `un segundo toque mientras se escribe el cambio no lo repite`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val respuesta = CompletableDeferred<Result<Unit>>()
        var pedidos = 0
        entrenamientos.alReemplazar = { _, _, _ ->
            pedidos++
            respuesta.await()
        }
        val viewModel = crearViewModel()
        suscribir(viewModel)
        viewModel.abrir(ModoDelSelector.Cambiar("er1"))
        runCurrent()

        viewModel.onEjercicioElegido(APERTURAS)
        viewModel.onEjercicioElegido(APERTURAS)
        runCurrent()
        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(1, pedidos)
    }

    @Test
    fun `si no se puede escribir el cambio avisa, el selector sigue abierto y se puede volver a intentar`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerCatalogo()
            ponerSesion()
            entrenamientos.alReemplazar = { _, _, _ -> Result.failure(ErrorDeEntrenamiento.NoSePudoGuardar()) }
            val viewModel = crearViewModel()
            suscribir(viewModel)
            viewModel.abrir(ModoDelSelector.Cambiar("er1"))
            runCurrent()

            viewModel.eventos.test {
                viewModel.onEjercicioElegido(APERTURAS)
                advanceUntilIdle()
                assertEquals(EventoDelSelector.NoSePudoCambiar, awaitItem())

                entrenamientos.alReemplazar = { _, _, _ -> Result.success(Unit) }
                viewModel.onEjercicioElegido(APERTURAS)
                advanceUntilIdle()
                assertEquals(EventoDelSelector.Cambiado("er1", PRESS_BANCA.nombre, APERTURAS.nombre), awaitItem())
            }
        }

    @Test
    fun `elegir un ejercicio al agregar solo avisa cual es y no escribe nada`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()

        viewModel.eventos.test {
            viewModel.onEjercicioElegido(APERTURAS)
            advanceUntilIdle()

            assertEquals(EventoDelSelector.ElegidoParaAgregar(APERTURAS.id), awaitItem())
            // Si vuelve atrás desde Registrar serie, puede elegir otro.
            viewModel.onEjercicioElegido(REMO.copy(id = "e-otro"))
            advanceUntilIdle()
            assertEquals(EventoDelSelector.ElegidoParaAgregar("e-otro"), awaitItem())
        }
        assertTrue(entrenamientos.extrasNuevos.isEmpty())
        assertTrue(entrenamientos.registradas.isEmpty())
    }

    @Test
    fun `un extra con series cuenta como ya presente en los dos modos y sin series ya no existe`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerCatalogo()
            val extra = extraDePrueba("x1", ejercicioId = APERTURAS.id, nombre = APERTURAS.nombre)
            entrenamientos.ponerSesion(sesionDePrueba(ejercicios = listOf(press, remoPlanificado, extra)))
            entrenamientos.ponerSeries(listOf(serieDeExtra("s1", APERTURAS.id)))
            val viewModel = crearViewModel()
            suscribir(viewModel)

            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()
            assertEquals(setOf(PRESS_BANCA.id, REMO.id, APERTURAS.id), viewModel.contenido().idsEnLaSesion)
            viewModel.abrir(ModoDelSelector.Cambiar("er1"))
            runCurrent()
            assertEquals(setOf(PRESS_BANCA.id, REMO.id, APERTURAS.id), viewModel.contenido().idsEnLaSesion)

            // Al deshacer su única serie el extra se borra de la sesión: se puede volver a elegir, en ambos modos.
            entrenamientos.ponerSeries(emptyList())
            ponerSesion()
            runCurrent()
            assertEquals(setOf(PRESS_BANCA.id, REMO.id), viewModel.contenido().idsEnLaSesion)
            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()
            assertEquals(setOf(PRESS_BANCA.id, REMO.id), viewModel.contenido().idsEnLaSesion)
        }

    @Test
    fun `buscar espera a que se deje de escribir y combina texto y grupo`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()

        viewModel.onTextoChange("re")
        viewModel.onTextoChange("remo")
        runCurrent()
        assertEquals(3, viewModel.contenido().ejercicios?.size)

        advanceTimeBy(300)
        runCurrent()
        assertEquals(listOf(REMO.nombre), viewModel.nombres())
        assertEquals("remo", viewModel.contenido().texto)

        viewModel.onGrupoChange(PECHO.id)
        runCurrent()
        assertTrue(viewModel.nombres().isEmpty())
        assertEquals(VistaDelSelector.SinResultados, viewModel.contenido().vista)
        assertTrue(viewModel.contenido().hayFiltros)

        viewModel.limpiarFiltros()
        runCurrent()
        assertEquals(3, viewModel.contenido().ejercicios?.size)
        assertFalse(viewModel.contenido().hayFiltros)
    }

    @Test
    fun `el texto de la busqueda tiene un maximo de 100 caracteres`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)
        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()

        viewModel.onTextoChange("a".repeat(150))
        runCurrent()

        assertEquals(100, viewModel.contenido().texto.length)
    }

    @Test
    fun `al agregar el filtro se recuerda entre visitas y al cambiar parte siempre del grupo del original`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerCatalogo()
            ponerSesion()
            val viewModel = crearViewModel()
            suscribir(viewModel)
            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()
            viewModel.onTextoChange("remo")
            viewModel.onGrupoChange(ESPALDA.id)
            advanceTimeBy(300)
            runCurrent()

            viewModel.abrir(ModoDelSelector.Cambiar("er1"))
            viewModel.onGrupoChange(null)
            viewModel.onTextoChange("ap")
            advanceTimeBy(300)
            runCurrent()
            assertEquals("ap", viewModel.contenido().texto)

            viewModel.abrir(ModoDelSelector.Agregar)
            advanceTimeBy(300)
            runCurrent()
            assertEquals("remo", viewModel.contenido().texto)
            assertEquals(ESPALDA.id, viewModel.contenido().grupoSeleccionadoId)

            // Cada vez que se abre para cambiar vuelve al grupo del original, sin el texto de la visita anterior.
            viewModel.abrir(ModoDelSelector.Cambiar("er1"))
            advanceTimeBy(300)
            runCurrent()
            assertEquals("", viewModel.contenido().texto)
            assertEquals(PECHO.id, viewModel.contenido().grupoSeleccionadoId)
        }

    @Test
    fun `con copia local no descarga nada y la lista aparece sin esperar`() = runTest(mainDispatcherRule.dispatcher) {
        ponerCatalogo()
        ponerSesion()
        val viewModel = crearViewModel()
        suscribir(viewModel)

        assertEquals(VistaDelSelector.Cargando, viewModel.contenido().vista)
        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()

        assertEquals(VistaDelSelector.Lista, viewModel.contenido().vista)
        assertEquals(0, catalogo.sincronizacionesSolicitadas)
    }

    @Test
    fun `sin catalogo y sin red muestra todavia no bajamos los ejercicios sin spinner infinito`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            catalogo.alSincronizar = { Result.failure(ErrorDeCatalogo.SinConexion()) }
            val viewModel = crearViewModel()
            suscribir(viewModel)

            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()

            assertEquals(VistaDelSelector.SinConexion, viewModel.contenido().vista)
            assertEquals(1, catalogo.sincronizacionesSolicitadas)
            assertFalse(viewModel.contenido().sincronizando)
        }

    @Test
    fun `una descarga que no responde se corta a los 10 segundos como sin conexion`() = runTest(mainDispatcherRule.dispatcher) {
        ponerSesion()
        catalogo.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()
        suscribir(viewModel)

        viewModel.abrir(ModoDelSelector.Agregar)
        runCurrent()
        assertEquals(VistaDelSelector.Cargando, viewModel.contenido().vista)
        assertTrue(viewModel.contenido().sincronizando)

        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(VistaDelSelector.Cargando, viewModel.contenido().vista)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(VistaDelSelector.SinConexion, viewModel.contenido().vista)
    }

    @Test
    fun `un error del servidor sin catalogo local es otro mensaje y el catalogo vacio tambien`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            catalogo.alSincronizar = { Result.failure(ErrorDeCatalogo.Inesperado()) }
            val viewModel = crearViewModel()
            suscribir(viewModel)

            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()
            assertEquals(VistaDelSelector.Error, viewModel.contenido().vista)

            catalogo.alSincronizar = { Result.success(Unit) }
            viewModel.onReintentar()
            runCurrent()
            assertEquals(VistaDelSelector.CatalogoVacio, viewModel.contenido().vista)
        }

    @Test
    fun `reintentar sin conexion avisa al instante sin descargar y con conexion descarga y muestra la lista`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerSesion()
            catalogo.alSincronizar = { Result.failure(ErrorDeCatalogo.SinConexion()) }
            val viewModel = crearViewModel()
            suscribir(viewModel)
            viewModel.abrir(ModoDelSelector.Agregar)
            runCurrent()
            assertEquals(1, catalogo.sincronizacionesSolicitadas)

            conectividad.conectado = false
            viewModel.eventos.test {
                viewModel.onReintentar()
                runCurrent()

                assertEquals(EventoDelSelector.SinConexion, awaitItem())
            }
            assertEquals(1, catalogo.sincronizacionesSolicitadas)

            // Mientras reintenta el mensaje sigue a la vista y el botón pasa a cargando.
            conectividad.conectado = true
            val respuesta = CompletableDeferred<Result<Unit>>()
            catalogo.alSincronizar = {
                respuesta.await().also { ponerCatalogo() }
            }
            viewModel.onReintentar()
            runCurrent()
            assertEquals(VistaDelSelector.SinConexion, viewModel.contenido().vista)
            assertTrue(viewModel.contenido().sincronizando)

            respuesta.complete(Result.success(Unit))
            runCurrent()
            assertEquals(VistaDelSelector.Lista, viewModel.contenido().vista)
            assertEquals(2, catalogo.sincronizacionesSolicitadas)
        }
}
