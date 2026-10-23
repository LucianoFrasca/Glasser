package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.ESPALDA
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.PECHO
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.REMO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
class SelectorEjerciciosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeEjercicioRepository().apply {
        ponerCatalogo(listOf(PECHO, ESPALDA), listOf(PRESS_BANCA, APERTURAS, REMO))
    }
    // Se crea después de que la regla instale el dispatcher de test: el `stateIn` usa `viewModelScope`.
    private val viewModel by lazy { SelectorEjerciciosViewModel(repo) }

    /** Mantiene suscripto el `StateFlow` (usa `WhileSubscribed`) y deja correr lo pendiente. */
    private fun TestScope.observar() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
    }

    private val estado get() = viewModel.uiState.value

    @Test
    fun `muestra el catalogo local ordenado y los grupos`() = runTest(mainDispatcherRule.dispatcher) {
        observar()

        assertEquals(VistaSelector.Lista, estado.vista)
        assertEquals(listOf(APERTURAS, PRESS_BANCA, REMO), estado.ejercicios)
        assertEquals(listOf(PECHO, ESPALDA), estado.grupos)
        assertNull(estado.grupoSeleccionadoId)
    }

    @Test
    fun `al principio, antes de leer la copia local, esta cargando`() {
        assertEquals(VistaSelector.Cargando, estado.vista)
    }

    @Test
    fun `el texto se ve al instante pero la busqueda espera 300 ms sin tipeo`() = runTest(mainDispatcherRule.dispatcher) {
        observar()
        repo.textosBuscados.clear()

        viewModel.onTextoChange("pre")
        advanceTimeBy(100)
        viewModel.onTextoChange("pres")
        advanceTimeBy(100)
        viewModel.onTextoChange("press")
        runCurrent()
        assertEquals("press", estado.texto)
        advanceTimeBy(299)
        assertTrue("todavía no debería buscar: ${repo.textosBuscados}", repo.textosBuscados.isEmpty())

        advanceTimeBy(2)
        advanceUntilIdle()

        assertEquals(listOf("press"), repo.textosBuscados)
        assertEquals(listOf(PRESS_BANCA), estado.ejercicios)
    }

    @Test
    fun `vaciar el campo busca de inmediato`() = runTest(mainDispatcherRule.dispatcher) {
        observar()
        viewModel.onTextoChange("remo")
        advanceUntilIdle()
        assertEquals(listOf(REMO), estado.ejercicios)

        viewModel.onTextoChange("")
        advanceTimeBy(1)

        assertEquals(3, estado.ejercicios?.size)
    }

    @Test
    fun `el texto se corta a 100 caracteres`() = runTest(mainDispatcherRule.dispatcher) {
        observar()

        viewModel.onTextoChange("a".repeat(150))
        runCurrent()

        assertEquals(100, estado.texto.length)
    }

    @Test
    fun `filtrar por grupo, combinarlo con el texto y tocarlo de nuevo para sacarlo`() = runTest(mainDispatcherRule.dispatcher) {
        observar()

        viewModel.onGrupoChange(PECHO.id)
        advanceUntilIdle()
        assertEquals(listOf(APERTURAS, PRESS_BANCA), estado.ejercicios)

        viewModel.onTextoChange("press")
        advanceUntilIdle()
        assertEquals(listOf(PRESS_BANCA), estado.ejercicios)

        viewModel.onGrupoChange(PECHO.id)
        advanceUntilIdle()
        assertNull(estado.grupoSeleccionadoId)
        assertEquals(listOf(PRESS_BANCA), estado.ejercicios)
    }

    @Test
    fun `sin resultados ofrece limpiar los filtros y limpiarlos vuelve a la lista`() = runTest(mainDispatcherRule.dispatcher) {
        observar()
        viewModel.onGrupoChange(ESPALDA.id)
        viewModel.onTextoChange("press")
        advanceUntilIdle()

        assertEquals(VistaSelector.SinResultados, estado.vista)
        assertTrue(estado.hayFiltros)

        viewModel.limpiarFiltros()
        advanceUntilIdle()

        assertEquals(VistaSelector.Lista, estado.vista)
        assertFalse(estado.hayFiltros)
        assertEquals("", estado.texto)
    }

    @Test
    fun `sincronizar refresca el catalogo una sola vez aunque se pida dos`() = runTest(mainDispatcherRule.dispatcher) {
        observar()
        val respuesta = CompletableDeferred<Result<Unit>>()
        repo.alSincronizar = { respuesta.await() }

        viewModel.sincronizar()
        viewModel.sincronizar()
        runCurrent()
        assertTrue(estado.sincronizando)
        assertEquals(1, repo.sincronizacionesSolicitadas)

        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()

        assertFalse(estado.sincronizando)
        assertNull(estado.errorSincro)
        assertEquals(VistaSelector.Lista, estado.vista)
    }

    @Test
    fun `sin copia local mientras sincroniza se muestra cargando y al terminar, el catalogo`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerCatalogo(emptyList(), emptyList())
        val respuesta = CompletableDeferred<Result<Unit>>()
        repo.alSincronizar = { respuesta.await() }
        observar()
        assertEquals(VistaSelector.Cargando, estado.vista)

        viewModel.sincronizar()
        runCurrent()
        assertEquals(VistaSelector.Cargando, estado.vista)

        repo.ponerCatalogo(listOf(PECHO), listOf(PRESS_BANCA))
        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(VistaSelector.Lista, estado.vista)
    }

    @Test
    fun `sin copia local y sin conexion es un error con reintento`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerCatalogo(emptyList(), emptyList())
        repo.alSincronizar = { Result.failure(ErrorDeCatalogo.SinConexion()) }
        observar()

        viewModel.sincronizar()
        advanceUntilIdle()

        assertEquals(VistaSelector.Error, estado.vista)
        assertTrue(estado.errorSincro is ErrorDeCatalogo.SinConexion)

        repo.ponerCatalogo(listOf(PECHO), listOf(PRESS_BANCA))
        repo.alSincronizar = { Result.success(Unit) }
        viewModel.sincronizar()
        advanceUntilIdle()

        assertEquals(VistaSelector.Lista, estado.vista)
        assertNull(estado.errorSincro)
    }

    @Test
    fun `un fallo inesperado sin copia local tambien es un error`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerCatalogo(emptyList(), emptyList())
        repo.alSincronizar = { Result.failure(ErrorDeCatalogo.Inesperado()) }
        observar()

        viewModel.sincronizar()
        advanceUntilIdle()

        assertEquals(VistaSelector.Error, estado.vista)
        assertTrue(estado.errorSincro is ErrorDeCatalogo.Inesperado)
    }

    @Test
    fun `con copia local un fallo de sincronizacion deja la lista y solo avisa`() = runTest(mainDispatcherRule.dispatcher) {
        repo.alSincronizar = { Result.failure(ErrorDeCatalogo.SinConexion()) }
        observar()

        viewModel.sincronizar()
        advanceUntilIdle()

        assertEquals(VistaSelector.Lista, estado.vista)
        assertEquals(3, estado.ejercicios?.size)
        assertTrue(estado.errorSincro is ErrorDeCatalogo.SinConexion)
    }

    @Test
    fun `sin copia local y sin error el catalogo esta vacio`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerCatalogo(emptyList(), emptyList())
        observar()

        viewModel.sincronizar()
        advanceUntilIdle()

        assertEquals(VistaSelector.CatalogoVacio, estado.vista)
    }

    @Test
    fun `si el servidor no responde en 10 segundos se toma como falta de conexion`() = runTest(mainDispatcherRule.dispatcher) {
        repo.ponerCatalogo(emptyList(), emptyList())
        repo.alSincronizar = {
            delay(60_000)
            Result.success(Unit)
        }
        observar()

        viewModel.sincronizar()
        advanceTimeBy(9_999)
        assertEquals(VistaSelector.Cargando, estado.vista)
        advanceTimeBy(2)
        advanceUntilIdle()

        assertEquals(VistaSelector.Error, estado.vista)
        assertTrue(estado.errorSincro is ErrorDeCatalogo.SinConexion)
    }
}
