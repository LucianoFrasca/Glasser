package com.glasser.android.feature.progreso.ui

import app.cash.turbine.test
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.testutil.FakeProgresoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.fotoDePrueba
import com.glasser.android.testutil.pesoDePrueba
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ProgresoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val hoy = LocalDate.of(2026, 10, 30)
    private var ahora = hoy.atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant()
    private val reloj = { ahora }
    private val repositorio = FakeProgresoRepository()

    private fun TestScope.crear(): ProgresoViewModel {
        val viewModel = ProgresoViewModel(repositorio, reloj)
        runCurrent()
        return viewModel
    }

    @Test
    fun `al abrir pide un refresco y no bloquea la pantalla`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        repositorio.alRefrescar = { respuesta.await() }
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        val viewModel = crear()

        // La red sigue sin responder y los datos de Room ya se ven.
        assertEquals(1, repositorio.refrescos)
        assertFalse(viewModel.uiState.value.cargando)
        assertEquals(725, viewModel.uiState.value.peso.actual?.decimasKg)
        respuesta.complete(Result.success(Unit))
    }

    @Test
    fun `antes de que Room responda no hay nada que mostrar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = ProgresoViewModel(repositorio, reloj)

        assertTrue(viewModel.uiState.value.cargando)
        assertEquals(hoy, viewModel.uiState.value.hoy)
        runCurrent()
        assertFalse(viewModel.uiState.value.cargando)
        assertTrue(viewModel.uiState.value.vacio)
    }

    @Test
    fun `sin conexion al refrescar lo avisa y sigue mostrando lo local`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alRefrescar = { Result.failure(ErrorDeProgreso.SinConexion()) }
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        val viewModel = crear()

        assertTrue(viewModel.uiState.value.sinConexion)
        assertFalse(viewModel.uiState.value.errorDeLectura)
        assertEquals(725, viewModel.uiState.value.peso.actual?.decimasKg)
    }

    @Test
    fun `un refresco que sale bien no deja el aviso de sin conexion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()

        assertFalse(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `un error de lectura ofrece reintentar y al reintentar vuelve a leer`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.lecturaFallida = true
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        val viewModel = crear()

        assertTrue(viewModel.uiState.value.errorDeLectura)
        assertFalse(viewModel.uiState.value.cargando)

        repositorio.lecturaFallida = false
        viewModel.onReintentar()
        runCurrent()

        assertFalse(viewModel.uiState.value.errorDeLectura)
        assertEquals(725, viewModel.uiState.value.peso.actual?.decimasKg)
        assertEquals(2, repositorio.refrescos)
    }

    @Test
    fun `cuenta lo que espera subirse y lo que el backend rechazo`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(
            pesoDePrueba(hoy, 725, EstadoDePeso.PENDIENTE),
            pesoDePrueba(hoy.minusDays(1), 730, EstadoDePeso.ERROR),
            pesoDePrueba(hoy.minusDays(2), 735),
        )
        repositorio.fotos.value = listOf(
            fotoDePrueba("f1", estado = EstadoDeFoto.PENDIENTE_DE_SUBIDA),
            fotoDePrueba("f2", estado = EstadoDeFoto.ERROR),
            fotoDePrueba("f3", estado = EstadoDeFoto.ERROR),
            fotoDePrueba("f4"),
        )
        val viewModel = crear()
        // Los pendientes esperan el antirrebote de 5 s antes de mostrar "Sin enviar" (D-148).
        ahora = ahora.plusSeconds(6)
        advanceTimeBy(6_000)
        runCurrent()
        val estado = viewModel.uiState.value

        assertEquals(2, estado.sinEnviar)
        assertEquals(1, estado.pesosRechazados)
        assertEquals(2, estado.fotosRechazadas)
    }

    @Test
    fun `al borrar el ultimo peso el actual pasa a ser el anterior`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725), pesoDePrueba(hoy.minusDays(1), 730))
        val viewModel = crear()

        repositorio.pesos.value = repositorio.pesos.value.drop(1)
        runCurrent()

        assertEquals(730, viewModel.uiState.value.peso.actual?.decimasKg)
        assertNull(viewModel.uiState.value.peso.variacionDesdeInicioDecimas)
    }

    @Test
    fun `borrar un peso lo pide para ese dia y avisa`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrarPeso(hoy)
            runCurrent()

            assertEquals(EventoDeProgreso.PesoBorrado, awaitItem())
        }
        assertEquals(listOf(hoy), repositorio.pesosBorrados)
    }

    @Test
    fun `borrar sin conexion avisa y no cambia nada de lo local`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        repositorio.alBorrarPeso = { Result.failure(ErrorDeProgreso.SinConexion()) }
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrarPeso(hoy)
            runCurrent()

            assertEquals(EventoDeProgreso.SinConexionParaBorrar, awaitItem())
        }
        assertEquals(725, viewModel.uiState.value.peso.actual?.decimasKg)
        assertFalse(viewModel.uiState.value.borrando)
    }

    @Test
    fun `otro error al borrar tambien avisa`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alBorrarPeso = { Result.failure(ErrorDeProgreso.Inesperado()) }
        val viewModel = crear()

        viewModel.eventos.test {
            viewModel.onBorrarPeso(hoy)
            runCurrent()

            assertEquals(EventoDeProgreso.NoSePudoBorrar, awaitItem())
        }
    }

    @Test
    fun `un segundo toque mientras se borra no pide otro borrado`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        repositorio.alBorrarPeso = { respuesta.await() }
        val viewModel = crear()

        viewModel.onBorrarPeso(hoy)
        runCurrent()
        assertTrue(viewModel.uiState.value.borrando)
        viewModel.onBorrarPeso(hoy)
        runCurrent()
        respuesta.complete(Result.success(Unit))
        runCurrent()

        assertEquals(1, repositorio.pesosBorrados.size)
        assertFalse(viewModel.uiState.value.borrando)
    }

    @Test
    fun `sin enviar espera 5 segundos y una foto cuenta desde que se guardo`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725, EstadoDePeso.PENDIENTE))
        repositorio.fotos.value = listOf(fotoDePrueba("vieja", estado = EstadoDeFoto.PENDIENTE_DE_SUBIDA))
        val viewModel = crear()

        // La foto se guardó hace mucho: ya muestra la marca. El peso recién se ve pendiente: todavía no.
        assertEquals(setOf("vieja"), viewModel.uiState.value.marcadosSinEnviar)
        assertEquals(1, viewModel.uiState.value.sinEnviar)

        ahora = ahora.plusSeconds(5)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(setOf("vieja", "peso-$hoy"), viewModel.uiState.value.marcadosSinEnviar)
        assertEquals(2, viewModel.uiState.value.sinEnviar)
    }

    @Test
    fun `lo rechazado se muestra al instante sin antirrebote`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725, EstadoDePeso.ERROR))
        val viewModel = crear()

        assertEquals(1, viewModel.uiState.value.pesosRechazados)
    }

    @Test
    fun `sin la marca local de consentimiento la pantalla lo pide`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.consentimiento.value = false
        val viewModel = crear()

        assertTrue(viewModel.uiState.value.sinConsentimiento)
        repositorio.consentimiento.value = true
        runCurrent()
        assertFalse(viewModel.uiState.value.sinConsentimiento)
    }

    @Test
    fun `un 409 de consentimiento al refrescar lo pide aunque la marca local diga que si y un refresco bueno lo limpia`() =
        runTest(mainDispatcherRule.dispatcher) {
            repositorio.alRefrescar = { Result.failure(ErrorDeProgreso.SinConsentimiento()) }
            val viewModel = crear()
            assertTrue(viewModel.uiState.value.sinConsentimiento)

            repositorio.alRefrescar = { Result.success(Unit) }
            viewModel.onPantallaVisible()
            viewModel.onPantallaVisible()
            runCurrent()

            assertFalse(viewModel.uiState.value.sinConsentimiento)
        }

    @Test
    fun `un 409 de consentimiento al borrar tambien lo pide`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alBorrarPeso = { Result.failure(ErrorDeProgreso.SinConsentimiento()) }
        val viewModel = crear()

        viewModel.onBorrarPeso(hoy)
        runCurrent()

        assertTrue(viewModel.uiState.value.sinConsentimiento)
    }

    @Test
    fun `cada vez que la pantalla vuelve a verse refresca de nuevo y la primera no repite el de la apertura`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crear()
            viewModel.onPantallaVisible()
            runCurrent()
            assertEquals(1, repositorio.refrescos)

            repositorio.alRefrescar = { Result.failure(ErrorDeProgreso.SinConexion()) }
            viewModel.onPantallaVisible()
            runCurrent()

            assertEquals(2, repositorio.refrescos)
            assertTrue(viewModel.uiState.value.sinConexion)
        }

    @Test
    fun `el esqueleto aparece con Room vacio hasta que la red responde`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        repositorio.alRefrescar = { respuesta.await() }
        val viewModel = crear()

        assertTrue(viewModel.uiState.value.esqueleto)
        respuesta.complete(Result.success(Unit))
        runCurrent()
        assertFalse(viewModel.uiState.value.esqueleto)
    }

    @Test
    fun `el esqueleto no espera mas de 10 segundos ni aparece si ya hay datos`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alRefrescar = { CompletableDeferred<Result<Unit>>().await() }
        val viewModel = crear()
        assertTrue(viewModel.uiState.value.esqueleto)

        advanceTimeBy(10_001)
        runCurrent()
        assertFalse(viewModel.uiState.value.esqueleto)
    }

    @Test
    fun `con datos en Room no hay esqueleto aunque la red no responda`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        repositorio.alRefrescar = { CompletableDeferred<Result<Unit>>().await() }

        assertFalse(crear().uiState.value.esqueleto)
    }
}
