package com.glasser.android.feature.progreso.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeProgresoRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.pesoDePrueba
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RegistrarPesoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val hoy = LocalDate.of(2026, 10, 30)
    private val reloj = { hoy.atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant() }
    private val repositorio = FakeProgresoRepository()
    private val conectividad = FakeConectividad()

    private fun TestScope.crear(fecha: String? = null): RegistrarPesoViewModel {
        val argumentos = if (fecha == null) emptyMap() else mapOf(ARGUMENTO_FECHA_DEL_PESO to fecha)
        val viewModel = RegistrarPesoViewModel(SavedStateHandle(argumentos), repositorio, conectividad, reloj)
        runCurrent()
        return viewModel
    }

    @Test
    fun `arranca con el ultimo peso y Hoy`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy.minusDays(2), 725))
        val estado = crear().uiState.value

        assertTrue(estado.cargado)
        assertEquals("72,5", estado.texto)
        assertEquals(hoy, estado.fecha)
        assertTrue(estado.puedeGuardar)
    }

    @Test
    fun `sin ningun peso el campo arranca vacio y no se puede guardar`() = runTest(mainDispatcherRule.dispatcher) {
        val estado = crear().uiState.value

        assertTrue(estado.cargado)
        assertEquals("", estado.texto)
        assertEquals(PesoIngresado.Vacio, estado.peso)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `con un dia pedido arranca en ese dia con su valor`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725), pesoDePrueba(hoy.minusDays(2), 740))
        val estado = crear(fecha = hoy.minusDays(2).toString()).uiState.value

        assertEquals(hoy.minusDays(2), estado.fecha)
        assertEquals("74", estado.texto)
        assertEquals(740, estado.pesoDelDia)
    }

    @Test
    fun `un dia pedido fuera de los 7 permitidos se cambia por hoy`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))

        assertEquals(hoy, crear(fecha = hoy.minusDays(30).toString()).uiState.value.fecha)
        assertEquals(hoy, crear(fecha = "no es una fecha").uiState.value.fecha)
    }

    @Test
    fun `acepta entero decimal con coma y con punto`() {
        assertEquals(PesoIngresado.Valido(720), validarPeso("72"))
        assertEquals(PesoIngresado.Valido(725), validarPeso("72,5"))
        assertEquals(PesoIngresado.Valido(725), validarPeso("72.5"))
        assertEquals(PesoIngresado.Valido(725), validarPeso(" 72,50 "))
    }

    @Test
    fun `rechaza vacio texto mas de un decimal y fuera de rango`() {
        assertEquals(PesoIngresado.Vacio, validarPeso(""))
        assertEquals(PesoIngresado.Vacio, validarPeso(","))
        assertEquals(PesoIngresado.NoEsNumero, validarPeso("abc"))
        assertEquals(PesoIngresado.NoEsNumero, validarPeso("72,5,1"))
        assertEquals(PesoIngresado.NoEsNumero, validarPeso("-72"))
        assertEquals(PesoIngresado.DemasiadosDecimales, validarPeso("72,55"))
        assertEquals(PesoIngresado.FueraDeRango, validarPeso("19,9"))
        assertEquals(PesoIngresado.FueraDeRango, validarPeso("500,1"))
        assertEquals(PesoIngresado.Valido(200), validarPeso("20"))
        assertEquals(PesoIngresado.Valido(5_000), validarPeso("500"))
    }

    @Test
    fun `el stepper suma y resta medio kilo desde el valor del campo`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy, 725))
        val viewModel = crear()

        viewModel.onPesoPaso(73.0)
        assertEquals("73", viewModel.uiState.value.texto)
        viewModel.onPesoPaso(72.5)
        assertEquals("72,5", viewModel.uiState.value.texto)
    }

    @Test
    fun `sin peso previo el stepper parte de 70 kilos`() = runTest(mainDispatcherRule.dispatcher) {
        assertEquals(700, crear().uiState.value.baseDelStepperDecimas)
    }

    @Test
    fun `avisa cuando el valor es muy distinto del ultimo y no bloquea`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy.minusDays(1), 725))
        val viewModel = crear()

        viewModel.onPesoChange("90")
        assertTrue(viewModel.uiState.value.muyDistinto)
        assertTrue(viewModel.uiState.value.puedeGuardar)
        viewModel.onPesoChange("82,5")
        assertFalse(viewModel.uiState.value.muyDistinto)
    }

    @Test
    fun `elegir un dia con peso cargado anticipa el reemplazo y uno fuera de rango se ignora`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.pesos.value = listOf(pesoDePrueba(hoy.minusDays(3), 740))
        val viewModel = crear()

        viewModel.onFechaChange(hoy.minusDays(3))
        assertEquals(740, viewModel.uiState.value.pesoDelDia)
        viewModel.onFechaChange(hoy.minusDays(1))
        assertEquals(null, viewModel.uiState.value.pesoDelDia)
        viewModel.onFechaChange(hoy.minusDays(7))
        assertEquals(hoy.minusDays(1), viewModel.uiState.value.fecha)
        viewModel.onFechaChange(hoy.plusDays(1))
        assertEquals(hoy.minusDays(1), viewModel.uiState.value.fecha)
    }

    @Test
    fun `guardar manda el dia y los kilos exactos y avisa si no hay conexion`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        val viewModel = crear()
        viewModel.onPesoChange("72,5")
        viewModel.onFechaChange(hoy.minusDays(1))

        viewModel.eventos.test {
            viewModel.onGuardar()
            runCurrent()

            assertEquals(EventoDeRegistrarPeso.Guardado(sinConexion = true), awaitItem())
        }
        assertEquals(listOf(hoy.minusDays(1) to BigDecimal("72.5")), repositorio.pesosRegistrados)
    }

    @Test
    fun `guardar con conexion avisa sin el texto de la cola`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.onPesoChange("72")

        viewModel.eventos.test {
            viewModel.onGuardar()
            runCurrent()

            assertEquals(EventoDeRegistrarPeso.Guardado(sinConexion = false), awaitItem())
        }
    }

    @Test
    fun `un segundo toque mientras se guarda no guarda dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<String>>()
        repositorio.alRegistrarPeso = { _, _ -> respuesta.await() }
        val viewModel = crear()
        viewModel.onPesoChange("72")

        viewModel.onGuardar()
        runCurrent()
        assertTrue(viewModel.uiState.value.guardando)
        assertFalse(viewModel.uiState.value.puedeGuardar)
        viewModel.onGuardar()
        runCurrent()
        respuesta.complete(Result.success("id"))
        runCurrent()

        assertEquals(1, repositorio.pesosRegistrados.size)
    }

    @Test
    fun `un valor invalido no se guarda`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crear()
        viewModel.onPesoChange("72,55")

        viewModel.onGuardar()
        runCurrent()

        assertTrue(repositorio.pesosRegistrados.isEmpty())
    }

    @Test
    fun `si falla el guardado local conserva el valor y se puede reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        repositorio.alRegistrarPeso = { _, _ -> Result.failure(ErrorDeProgreso.NoSePudoGuardar()) }
        val viewModel = crear()
        viewModel.onPesoChange("72,5")

        viewModel.onGuardar()
        runCurrent()

        val estado = viewModel.uiState.value
        assertTrue(estado.errorAlGuardar)
        assertFalse(estado.guardando)
        assertEquals("72,5", estado.texto)
        assertTrue(estado.puedeGuardar)
    }
}
