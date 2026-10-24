package com.glasser.android.feature.entrenamiento.ui

import app.cash.turbine.test
import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeRutinaAlumnoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.rutinaDePrueba
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
class InicioAlumnoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val rutinas = FakeRutinaAlumnoRepository()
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

    private val rutina = rutinaDePrueba()

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel() = InicioAlumnoViewModel(rutinas, sesiones, conectividad)

    @Test
    fun `hasta que Room responde no hay estado que pintar`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()

        assertEquals(EstadoRutinaAlumno.Inicializando, viewModel.uiState.value.rutina)

        runCurrent()
        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)
    }

    @Test
    fun `con rutina en Room pasa de inicializando a contenido sin mostrar la espera`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()

        viewModel.uiState.test {
            assertEquals(EstadoRutinaAlumno.Inicializando, awaitItem().rutina)
            runCurrent()
            assertEquals(EstadoRutinaAlumno.ConRutina(rutina), awaitItem().rutina)
            expectNoEvents()
        }
    }

    @Test
    fun `mientras baja la rutina por primera vez muestra la espera y no bloquea`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        rutinas.alSincronizar = { respuesta.await() }
        val viewModel = crearViewModel()
        // runCurrent y no advanceUntilIdle: este último adelantaría el reloj virtual hasta el tope de 10 s.
        runCurrent()

        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)
        assertFalse(viewModel.uiState.value.revisando)

        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
        assertEquals(1, rutinas.sincronizaciones)
    }

    @Test
    fun `con rutina en Room se muestra al instante aunque la descarga siga en curso`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
    }

    @Test
    fun `el dia sugerido sin historial es el primero`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(dias = listOf("Día 1" to emptyList(), "Espalda" to emptyList())))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value.rutina as EstadoRutinaAlumno.ConRutina
        assertEquals(0, estado.posicionDiaSugerido)
        assertEquals("Día 1", estado.diaSugerido.nombre)
    }

    @Test
    fun `una rutina sin dias se trata como sin rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(dias = emptyList()))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
    }

    @Test
    fun `sin conexion y sin rutina en el celular pide conectarse y marca el indicador`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.NuncaDescargadaSinConexion, viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `un error del servidor o una cuenta no disponible sin rutina muestran el error de descarga`() =
        runTest(mainDispatcherRule.dispatcher) {
            listOf(ErrorDeRutinaAlumno.Inesperado(), ErrorDeRutinaAlumno.CuentaNoDisponible()).forEach { error ->
                rutinas.alSincronizar = { Result.failure(error) }
                val viewModel = crearViewModel()
                advanceUntilIdle()

                assertEquals(EstadoRutinaAlumno.ErrorDeDescarga, viewModel.uiState.value.rutina)
                assertFalse(viewModel.uiState.value.sinConexion)
            }
        }

    @Test
    fun `con rutina en Room un error de refresco no se muestra pero la falta de conexion si`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `si la primera descarga pasa de 10 segundos termina en error`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        advanceTimeBy(TOPE_DE_DESCARGA_MS - 1)
        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(EstadoRutinaAlumno.ErrorDeDescarga, viewModel.uiState.value.rutina)
    }

    @Test
    fun `reintentar despues de un error trae la rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.Inesperado()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        rutinas.alSincronizar = {
            rutinas.ponerRutina(rutina)
            Result.success(Unit)
        }
        viewModel.onReintentar()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
        assertEquals(2, rutinas.sincronizaciones)
    }

    @Test
    fun `volver a revisar sin conexion avisa una vez y sigue mostrando que no hay rutina`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)

        viewModel.sinConexionAlRevisar.test {
            rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
            viewModel.onReintentar()
            advanceUntilIdle()

            awaitItem()
            expectNoEvents()
        }
        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `el intento automatico sin conexion no muestra el aviso de reintento`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()

        viewModel.sinConexionAlRevisar.test {
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `mientras revisa el boton queda deshabilitado y no se lanza otra descarga`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val respuesta = CompletableDeferred<Result<Unit>>()
        rutinas.alSincronizar = { respuesta.await() }
        viewModel.onReintentar()
        viewModel.onReintentar()
        runCurrent()

        assertTrue(viewModel.uiState.value.revisando)
        assertEquals(2, rutinas.sincronizaciones)

        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.revisando)
    }

    @Test
    fun `saluda por el primer nombre y sin sesion no hay nombre`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals("Tomás", viewModel.uiState.value.nombre)

        sesiones.emitirSesion(null)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.nombre)
    }

    @Test
    fun `un nombre vacio o en blanco no saluda`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        listOf("", "   ").forEach { nombre ->
            sesiones.emitirSesion(sesiones.sesionEnMemoria!!.copy(nombre = nombre))
            advanceUntilIdle()
            assertNull("nombre \"$nombre\"", viewModel.uiState.value.nombre)
        }

        sesiones.emitirSesion(sesiones.sesionEnMemoria!!.copy(nombre = "  Ana María "))
        advanceUntilIdle()
        assertEquals("Ana", viewModel.uiState.value.nombre)
    }

    @Test
    fun `refleja los registros sin enviar del alumno`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(RegistrosSinSincronizar.NINGUNO, viewModel.uiState.value.registros)

        sesiones.registros.value = RegistrosSinSincronizar(pendientes = 2, conError = 1)
        advanceUntilIdle()

        assertEquals(RegistrosSinSincronizar(pendientes = 2, conError = 1), viewModel.uiState.value.registros)
    }

    @Test
    fun `cerrar sesion pregunta primero y cancelar no la cierra`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesiones.llamadasLogout)

        viewModel.onCancelarCierreDeSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesiones.llamadasLogout)
    }

    @Test
    fun `confirmar cierra la sesion una sola vez aunque se toque dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(1, sesiones.llamadasLogout)
        assertFalse(viewModel.uiState.value.confirmandoCierre)
        assertTrue(viewModel.uiState.value.cerrandoSesion)
    }

    @Test
    fun `confirmar sin haber preguntado no cierra la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(0, sesiones.llamadasLogout)
    }

    @Test
    fun `cerrar sesion con registros sin enviar no se bloquea`() = runTest(mainDispatcherRule.dispatcher) {
        sesiones.registros.value = RegistrosSinSincronizar(pendientes = 3, conError = 0)
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(1, sesiones.llamadasLogout)
    }

    @Test
    fun `la conectividad se consulta al abrir el dialogo y no al crear el ViewModel`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(0, conectividad.consultas)
        assertFalse(viewModel.uiState.value.cierreSinConexion)

        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertEquals(1, conectividad.consultas)
        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertTrue(viewModel.uiState.value.cierreSinConexion)
    }

    @Test
    fun `el aviso de falta de conexion cambia si la conectividad cambia entre aperturas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.cierreSinConexion)
        viewModel.onCancelarCierreDeSesion()

        conectividad.conectado = false
        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.cierreSinConexion)
        viewModel.onCancelarCierreDeSesion()

        conectividad.conectado = true
        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.cierreSinConexion)
        assertEquals(3, conectividad.consultas)
    }

    @Test
    fun `con el dialogo abierto un segundo pedido no vuelve a consultar ni cambia el aviso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        conectividad.conectado = false
        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertEquals(1, conectividad.consultas)
        assertFalse(viewModel.uiState.value.cierreSinConexion)
    }

    @Test
    fun `si el logout falla el boton vuelve a estar disponible y se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        sesiones.alLogout = { throw IllegalStateException("sin disco") }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.errorAlCerrarSesion.test {
            viewModel.onCerrarSesion()
            viewModel.onConfirmarCierreDeSesion()
            advanceUntilIdle()

            awaitItem()
            expectNoEvents()
        }
        assertFalse(viewModel.uiState.value.cerrandoSesion)
        assertFalse(viewModel.uiState.value.confirmandoCierre)

        // Se puede volver a intentar.
        sesiones.alLogout = {}
        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()
        assertEquals(2, sesiones.llamadasLogout)
        assertTrue(viewModel.uiState.value.cerrandoSesion)
    }
}
