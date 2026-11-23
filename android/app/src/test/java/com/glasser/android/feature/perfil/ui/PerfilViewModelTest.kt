package com.glasser.android.feature.perfil.ui

import app.cash.turbine.test
import com.glasser.android.feature.auth.domain.AvisoDeCuentaEliminada
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.perfil.domain.ErrorDePerfil
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.FakePerfilRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.sesionDePrueba
import java.io.File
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
class PerfilViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val perfil = FakePerfilRepository()
    private val entrenamientos = FakeEntrenamientoRepository()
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
    private val aviso = AvisoDeCuentaEliminada()

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private fun crearViewModel() = PerfilViewModel(perfil, entrenamientos, sesiones, conectividad, aviso)

    private fun estadoDeEnvio(series: Int = 0, otras: Boolean = false) =
        EstadoDeEnvio(seriesSinEnviar = series, hayOtrasOperacionesSinEnviar = otras, seriesRechazadas = 0)

    @Test
    fun `muestra el nombre y el email de la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals("Tomás Medina", viewModel.uiState.value.nombre)
        assertEquals("tomas@mail.com", viewModel.uiState.value.email)
        assertEquals(EstadoDeExportacion.Reposo, viewModel.uiState.value.exportacion)
    }

    // --- Exportar ---

    @Test
    fun `exportar con exito vuelve a reposo y pide compartir el archivo`() = runTest(mainDispatcherRule.dispatcher) {
        val archivo = File("glasser-mis-datos-2026-11-23.json")
        perfil.alExportar = { Result.success(archivo) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onExportar()
            runCurrent()

            assertEquals(EventoDePerfil.CompartirExportacion(archivo), awaitItem())
            expectNoEvents()
        }
        assertEquals(EstadoDeExportacion.Reposo, viewModel.uiState.value.exportacion)
        assertEquals(1, perfil.exportaciones)
    }

    @Test
    fun `mientras exporta las filas quedan deshabilitadas y un segundo toque no repite el pedido`() =
        runTest(mainDispatcherRule.dispatcher) {
            val respuesta = CompletableDeferred<Result<File>>()
            perfil.alExportar = { respuesta.await() }
            val viewModel = crearViewModel()
            advanceUntilIdle()

            viewModel.onExportar()
            viewModel.onExportar()
            runCurrent()

            assertEquals(EstadoDeExportacion.Preparando, viewModel.uiState.value.exportacion)
            assertFalse(viewModel.uiState.value.filasHabilitadas)
            assertEquals(1, perfil.exportaciones)

            respuesta.complete(Result.success(File("a.json")))
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.filasHabilitadas)
        }

    @Test
    fun `mientras exporta no se pueden abrir los dialogos`() = runTest(mainDispatcherRule.dispatcher) {
        perfil.alExportar = { CompletableDeferred<Result<File>>().await() }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onExportar()
        viewModel.onEliminarCuenta()
        viewModel.onCerrarSesion()
        runCurrent()

        assertEquals(EstadoDeEliminacion.Cerrada, viewModel.uiState.value.eliminacion)
        assertEquals(EstadoDeCierre.NoPedido, viewModel.uiState.value.cierre)
    }

    @Test
    fun `exportar con un error del servidor muestra el error y se puede reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        perfil.alExportar = { Result.failure(ErrorDePerfil.Servidor()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onExportar()
        advanceUntilIdle()

        assertEquals(EstadoDeExportacion.ConError, viewModel.uiState.value.exportacion)
        assertTrue(viewModel.uiState.value.filasHabilitadas)

        perfil.alExportar = { Result.success(File("a.json")) }
        viewModel.onExportar()
        advanceUntilIdle()
        assertEquals(EstadoDeExportacion.Reposo, viewModel.uiState.value.exportacion)
        assertEquals(2, perfil.exportaciones)
    }

    @Test
    fun `exportar sin conexion no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onExportar()
        advanceUntilIdle()

        assertEquals(EstadoDeExportacion.SinConexion, viewModel.uiState.value.exportacion)
        assertEquals(0, perfil.exportaciones)
    }

    @Test
    fun `si el repositorio dice sin conexion se muestra el aviso de conexion`() = runTest(mainDispatcherRule.dispatcher) {
        perfil.alExportar = { Result.failure(ErrorDePerfil.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onExportar()
        advanceUntilIdle()

        assertEquals(EstadoDeExportacion.SinConexion, viewModel.uiState.value.exportacion)
    }

    @Test
    fun `si no hay con que compartir el archivo se muestra el error generico`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onNoSePudoCompartir()
        advanceUntilIdle()

        assertEquals(EstadoDeExportacion.ConError, viewModel.uiState.value.exportacion)
    }

    @Test
    fun `los registros sin enviar se informan para la nota de exportar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.envio.registrosSinEnviar)

        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 3))
        runCurrent()

        assertEquals(3, viewModel.uiState.value.envio.registrosSinEnviar)
    }

    // --- Eliminar la cuenta ---

    @Test
    fun `abrir el dialogo de eliminar consulta la conexion en ese momento`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(0, conectividad.consultas)

        conectividad.conectado = false
        viewModel.onEliminarCuenta()
        advanceUntilIdle()

        assertEquals(1, conectividad.consultas)
        assertEquals(EstadoDeEliminacion.Abierta(sinConexion = true), viewModel.uiState.value.eliminacion)
        assertEquals(0, perfil.eliminaciones)
    }

    @Test
    fun `cancelar cierra el dialogo de eliminar sin llamar al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onEliminarCuenta()
        runCurrent()
        assertEquals(EstadoDeEliminacion.Abierta(sinConexion = false), viewModel.uiState.value.eliminacion)

        viewModel.onCancelarEliminacion()
        advanceUntilIdle()

        assertEquals(EstadoDeEliminacion.Cerrada, viewModel.uiState.value.eliminacion)
        assertEquals(0, perfil.eliminaciones)
    }

    @Test
    fun `confirmar sin haber abierto el dialogo no elimina nada`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onConfirmarEliminacion()
        advanceUntilIdle()

        assertEquals(0, perfil.eliminaciones)
    }

    @Test
    fun `eliminar con exito cierra el dialogo y deja el aviso para Login`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        aviso.avisos.test {
            viewModel.onEliminarCuenta()
            viewModel.onConfirmarEliminacion()
            advanceUntilIdle()

            assertEquals(Unit, awaitItem())
            expectNoEvents()
        }
        assertEquals(EstadoDeEliminacion.Cerrada, viewModel.uiState.value.eliminacion)
        assertEquals(1, perfil.eliminaciones)
    }

    @Test
    fun `mientras elimina el dialogo no se cierra y un segundo toque no repite el pedido`() =
        runTest(mainDispatcherRule.dispatcher) {
            val respuesta = CompletableDeferred<Result<Unit>>()
            perfil.alEliminar = { respuesta.await() }
            val viewModel = crearViewModel()
            advanceUntilIdle()

            viewModel.onEliminarCuenta()
            viewModel.onConfirmarEliminacion()
            viewModel.onConfirmarEliminacion()
            viewModel.onCancelarEliminacion()
            runCurrent()

            assertEquals(EstadoDeEliminacion.Abierta(sinConexion = false, eliminando = true), viewModel.uiState.value.eliminacion)
            assertEquals(1, perfil.eliminaciones)

            respuesta.complete(Result.success(Unit))
            advanceUntilIdle()
            assertEquals(EstadoDeEliminacion.Cerrada, viewModel.uiState.value.eliminacion)
        }

    @Test
    fun `si eliminar falla el dialogo sigue abierto con el error y no hay aviso para Login`() =
        runTest(mainDispatcherRule.dispatcher) {
            perfil.alEliminar = { Result.failure(ErrorDePerfil.Servidor()) }
            val viewModel = crearViewModel()
            advanceUntilIdle()

            aviso.avisos.test {
                viewModel.onEliminarCuenta()
                viewModel.onConfirmarEliminacion()
                advanceUntilIdle()

                expectNoEvents()
            }
            assertEquals(
                EstadoDeEliminacion.Abierta(sinConexion = false, error = ErrorAlEliminar.Otro),
                viewModel.uiState.value.eliminacion,
            )

            // Se puede volver a intentar.
            perfil.alEliminar = { Result.success(Unit) }
            viewModel.onConfirmarEliminacion()
            advanceUntilIdle()
            assertEquals(EstadoDeEliminacion.Cerrada, viewModel.uiState.value.eliminacion)
            assertEquals(2, perfil.eliminaciones)
        }

    @Test
    fun `si el repositorio dice sin conexion al eliminar el error es de conexion`() = runTest(mainDispatcherRule.dispatcher) {
        perfil.alEliminar = { Result.failure(ErrorDePerfil.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onEliminarCuenta()
        viewModel.onConfirmarEliminacion()
        advanceUntilIdle()

        assertEquals(
            EstadoDeEliminacion.Abierta(sinConexion = false, error = ErrorAlEliminar.SinConexion),
            viewModel.uiState.value.eliminacion,
        )
    }

    @Test
    fun `confirmar eliminar sin conexion no llama al repositorio y muestra el error de conexion`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()
            viewModel.onEliminarCuenta()
            runCurrent()

            conectividad.conectado = false
            viewModel.onConfirmarEliminacion()
            advanceUntilIdle()

            assertEquals(0, perfil.eliminaciones)
            assertEquals(
                EstadoDeEliminacion.Abierta(sinConexion = false, error = ErrorAlEliminar.SinConexion),
                viewModel.uiState.value.eliminacion,
            )
        }

    @Test
    fun `el dialogo de eliminar cuenta lo pendiente aunque no se hayan enviado`() = runTest(mainDispatcherRule.dispatcher) {
        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 2))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onEliminarCuenta()
        runCurrent()

        assertTrue(viewModel.uiState.value.eliminacion is EstadoDeEliminacion.Abierta)
        assertEquals(2, viewModel.uiState.value.envio.registrosSinEnviar)
    }

    @Test
    fun `el dialogo de eliminar avisa si solo hay otras operaciones sin enviar`() = runTest(mainDispatcherRule.dispatcher) {
        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(otras = true))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.envio.registrosSinEnviar)
        assertTrue(viewModel.uiState.value.envio.hayOtrasOperacionesSinEnviar)
    }

    // --- Cerrar sesión (antes en Hoy) ---

    @Test
    fun `cerrar sesion pregunta primero y cancelar no la cierra`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertEquals(EstadoDeCierre.Preguntando(sinConexion = false), viewModel.uiState.value.cierre)
        assertEquals(0, sesiones.llamadasLogout)

        viewModel.onCancelarCierreDeSesion()
        advanceUntilIdle()
        assertEquals(EstadoDeCierre.NoPedido, viewModel.uiState.value.cierre)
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
        assertEquals(EstadoDeCierre.Cerrando, viewModel.uiState.value.cierre)
        assertFalse(viewModel.uiState.value.filasHabilitadas)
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
        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 3))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(1, sesiones.llamadasLogout)
    }

    @Test
    fun `el dialogo de cierre sabe si hay un entrenamiento en curso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hayEntrenamientoEnCurso)

        entrenamientos.ponerSesion(sesionDePrueba(id = "e1", ejercicios = listOf(ejercicioDeSesionDePrueba("er1"))))
        advanceUntilIdle()
        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.cierre is EstadoDeCierre.Preguntando)
        assertTrue(viewModel.uiState.value.hayEntrenamientoEnCurso)
    }

    @Test
    fun `la conectividad se consulta al abrir el dialogo de cierre y no al crear el ViewModel`() =
        runTest(mainDispatcherRule.dispatcher) {
            conectividad.conectado = false
            val viewModel = crearViewModel()
            advanceUntilIdle()
            assertEquals(0, conectividad.consultas)

            viewModel.onCerrarSesion()
            advanceUntilIdle()

            assertEquals(1, conectividad.consultas)
            assertEquals(EstadoDeCierre.Preguntando(sinConexion = true), viewModel.uiState.value.cierre)
        }

    @Test
    fun `con el dialogo de cierre abierto un segundo pedido no vuelve a consultar ni cambia el aviso`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()

            viewModel.onCerrarSesion()
            conectividad.conectado = false
            viewModel.onCerrarSesion()
            advanceUntilIdle()

            assertEquals(1, conectividad.consultas)
            assertEquals(EstadoDeCierre.Preguntando(sinConexion = false), viewModel.uiState.value.cierre)
        }

    @Test
    fun `si el logout falla las filas vuelven a estar disponibles y se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        sesiones.alLogout = { throw IllegalStateException("sin disco") }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventos.test {
            viewModel.onCerrarSesion()
            viewModel.onConfirmarCierreDeSesion()
            advanceUntilIdle()

            assertEquals(EventoDePerfil.ErrorAlCerrarSesion, awaitItem())
            expectNoEvents()
        }
        assertEquals(EstadoDeCierre.NoPedido, viewModel.uiState.value.cierre)
        assertTrue(viewModel.uiState.value.filasHabilitadas)

        // Se puede volver a intentar.
        sesiones.alLogout = {}
        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()
        assertEquals(2, sesiones.llamadasLogout)
        assertEquals(EstadoDeCierre.Cerrando, viewModel.uiState.value.cierre)
    }

    @Test
    fun `sin sesion no hay nombre ni email`() = runTest(mainDispatcherRule.dispatcher) {
        val sinSesion = PerfilViewModel(perfil, entrenamientos, FakeSesionRepository(), conectividad, aviso)
        advanceUntilIdle()

        assertNull(sinSesion.uiState.value.nombre)
        assertNull(sinSesion.uiState.value.email)
    }
}
