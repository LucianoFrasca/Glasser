package com.glasser.android.feature.progreso.ui

import app.cash.turbine.test
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.LimitesProgreso
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeProgresoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.fotoDePrueba
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NuevaFotoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val hoy = LocalDate.of(2026, 10, 30)
    private val reloj = { hoy.atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant() }
    private val repositorio = FakeProgresoRepository()
    private val conectividad = FakeConectividad()
    private val uri = "content://com.glasser.android.progreso.fileprovider/progreso_camara/foto.jpg"

    private fun TestScope.crear(): NuevaFotoViewModel {
        val viewModel = NuevaFotoViewModel(repositorio, conectividad, reloj)
        runCurrent()
        return viewModel
    }

    @Test
    fun `arranca en la camara y elegir una foto pasa a la vista previa`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        assertNull(viewModel.uiState.value.foto)

        viewModel.onFotoElegida(uri)

        assertEquals(uri, viewModel.uiState.value.foto)
        assertTrue(viewModel.uiState.value.puedeUsarla)
        assertEquals(hoy, viewModel.uiState.value.hoy)
    }

    @Test
    fun `sacar otra vuelve a la camara`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.onFotoElegida(uri)

        viewModel.onSacarOtra()

        assertNull(viewModel.uiState.value.foto)
    }

    @Test
    fun `usar la foto la guarda con la fecha de hoy y avisa si no hay conexion`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        val viewModel = crear()
        viewModel.onFotoElegida(uri)

        viewModel.eventos.test {
            viewModel.onUsarFoto()
            runCurrent()

            assertEquals(EventoDeNuevaFoto.Guardada(sinConexion = true), awaitItem())
        }
        assertEquals(listOf(hoy to uri), repositorio.fotosGuardadas)
    }

    @Test
    fun `sin foto elegida usar no hace nada`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()

        viewModel.onUsarFoto()
        runCurrent()

        assertTrue(repositorio.fotosGuardadas.isEmpty())
    }

    @Test
    fun `un segundo toque mientras se guarda no guarda dos veces y no deja sacar otra`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<String>>()
        repositorio.alGuardarFoto = { _, _ -> respuesta.await() }
        val viewModel = crear()
        viewModel.onFotoElegida(uri)

        viewModel.onUsarFoto()
        runCurrent()
        assertTrue(viewModel.uiState.value.guardando)
        viewModel.onUsarFoto()
        viewModel.onSacarOtra()
        viewModel.onFotoElegida("content://otra")
        runCurrent()
        respuesta.complete(Result.success("id"))
        runCurrent()

        assertEquals(1, repositorio.fotosGuardadas.size)
        assertEquals(uri, viewModel.uiState.value.foto)
    }

    @Test
    fun `con 100 fotos avisa del tope antes de intentar y no deja usarla`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.fotos.value = (1..LimitesProgreso.FOTOS_MAX).map { fotoDePrueba("f$it") }
        val viewModel = crear()
        viewModel.onFotoElegida(uri)

        val estado = viewModel.uiState.value
        assertEquals(ErrorDeFoto.LIMITE, estado.errorVisible)
        assertFalse(estado.puedeUsarla)
        viewModel.onUsarFoto()
        runCurrent()
        assertTrue(repositorio.fotosGuardadas.isEmpty())
    }

    @Test
    fun `con menos de 100 fotos no hay aviso de tope`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.fotos.value = (1 until LimitesProgreso.FOTOS_MAX).map { fotoDePrueba("f$it") }
        val viewModel = crear()
        viewModel.onFotoElegida(uri)

        assertNull(viewModel.uiState.value.errorVisible)
    }

    @Test
    fun `cada error tipado del repositorio tiene su mensaje y deja reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        val esperados = listOf(
            ErrorDeProgreso.LimiteDeFotos() to ErrorDeFoto.LIMITE,
            ErrorDeProgreso.FotoDemasiadoGrande() to ErrorDeFoto.DEMASIADO_PESADA,
            ErrorDeProgreso.NoSePudoGuardar() to ErrorDeFoto.SIN_ESPACIO,
            ErrorDeProgreso.ImagenIlegible() to ErrorDeFoto.ILEGIBLE,
            ErrorDeProgreso.Inesperado() to ErrorDeFoto.NO_SE_PUDO_GUARDAR,
        )
        for ((falla, error) in esperados) {
            repositorio.alGuardarFoto = { _, _ -> Result.failure(falla) }
            val viewModel = crear()
            viewModel.onFotoElegida(uri)

            viewModel.onUsarFoto()
            runCurrent()

            val estado = viewModel.uiState.value
            assertEquals(error, estado.error)
            assertFalse(estado.guardando)
            assertEquals(uri, estado.foto)
        }
    }

    @Test
    fun `sacar otra despues de un error limpia el mensaje`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alGuardarFoto = { _, _ -> Result.failure(ErrorDeProgreso.FotoDemasiadoGrande()) }
        val viewModel = crear()
        viewModel.onFotoElegida(uri)
        viewModel.onUsarFoto()
        runCurrent()

        viewModel.onSacarOtra()

        assertNull(viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.foto)
    }

    @Test
    fun `sin consentimiento no se puede elegir ni usar una foto`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.consentimiento.value = false
        val viewModel = crear()

        assertTrue(viewModel.uiState.value.sinConsentimiento)
        viewModel.onFotoElegida(uri)
        viewModel.onUsarFoto()
        runCurrent()

        assertNull(viewModel.uiState.value.foto)
        assertTrue(repositorio.fotosGuardadas.isEmpty())
    }
}
