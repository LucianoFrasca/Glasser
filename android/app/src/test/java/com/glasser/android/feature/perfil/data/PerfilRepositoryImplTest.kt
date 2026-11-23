package com.glasser.android.feature.perfil.data

import app.cash.turbine.test
import com.glasser.android.core.datastore.SesionActualDataStore
import com.glasser.android.feature.auth.domain.AvisoDeCuentaEliminada
import com.glasser.android.feature.perfil.domain.ErrorDePerfil
import com.glasser.android.testutil.CelularConCuentaDeAlumno
import com.glasser.android.testutil.FakePerfilApi
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioGuardado
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PerfilRepositoryImplTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val celular by lazy { CelularConCuentaDeAlumno(carpeta.root, scope, dispatcher) }
    private val api = FakePerfilApi()
    private val ahora = Instant.parse("2026-11-23T15:00:00Z")
    private val aviso = AvisoDeCuentaEliminada()
    private val repositorio by lazy {
        PerfilRepositoryImpl(
            api = api,
            sesion = SesionActualDataStore(celular.sesionLocal),
            archivos = celular.exportaciones,
            limpieza = celular.limpieza,
            aviso = aviso,
            reloj = { ahora },
            io = dispatcher,
        )
    }

    private val json = "{\n  \"generadoEn\": \"2026-11-23T15:00:00Z\"\n}"

    @After
    fun cerrar() {
        scope.cancel()
    }

    private fun nombreDeHoy(): String = "glasser-mis-datos-${ahora.atZone(ZoneId.systemDefault()).toLocalDate()}.json"

    // Exportar

    @Test
    fun `exportar escribe el JSON tal cual en el cache, con el nombre del dia, y reemplaza la exportacion anterior`() =
        runTest(dispatcher) {
            celular.cargar()
            api.alExportar = { json.toResponseBody("application/json".toMediaType()) }

            val archivo = repositorio.exportarDatos().getOrThrow()

            assertEquals(nombreDeHoy(), archivo.name)
            assertEquals(celular.directorioDeExportaciones, archivo.parentFile)
            assertEquals(json, archivo.readText())
            assertEquals(listOf(archivo.name), celular.directorioDeExportaciones.list()?.toList())
        }

    @Test
    fun `exportar sin red falla con SinConexion y no deja un archivo a medias`() = runTest(dispatcher) {
        api.alExportar = { throw IOException("sin red") }

        val error = repositorio.exportarDatos().exceptionOrNull()

        assertTrue(error is ErrorDePerfil.SinConexion)
        assertTrue(celular.directorioDeExportaciones.list().orEmpty().isEmpty())
    }

    @Test
    fun `exportar con un 5xx, un 403 o un 404 falla con Servidor`() = runTest(dispatcher) {
        for (codigo in listOf(500, 503, 403, 404)) {
            api.alExportar = { throw errorHttp(codigo) }

            assertTrue(repositorio.exportarDatos().exceptionOrNull() is ErrorDePerfil.Servidor)
        }
    }

    @Test
    fun `exportar con un 401 falla con SesionInvalida`() = runTest(dispatcher) {
        api.alExportar = { throw errorHttp(401, "NO_AUTENTICADO") }

        assertTrue(repositorio.exportarDatos().exceptionOrNull() is ErrorDePerfil.SesionInvalida)
    }

    @Test
    fun `exportar que pasa los 30 segundos falla con Servidor`() = runTest(dispatcher) {
        api.alExportar = {
            delay(31_000L)
            json.toResponseBody("application/json".toMediaType())
        }

        assertTrue(repositorio.exportarDatos().exceptionOrNull() is ErrorDePerfil.Servidor)
        assertTrue(celular.directorioDeExportaciones.list().orEmpty().isEmpty())
    }

    // Eliminar la cuenta

    @Test
    fun `eliminar con un 204 borra todo lo local del alumno y cierra la sesion`() = runTest(dispatcher) {
        celular.cargar()

        val resultado = repositorio.eliminarCuenta()

        assertTrue(resultado.isSuccess)
        assertEquals(1, api.eliminaciones)
        assertNull(celular.sesionLocal.leer())
        assertFalse(celular.quedaAlgoDelAlumno())
    }

    @Test
    fun `eliminar con exito deja el aviso para Login y cierra la sesion`() = runTest(dispatcher) {
        celular.cargar()
        aviso.avisos.test {
            val resultado = repositorio.eliminarCuenta()

            assertTrue(resultado.isSuccess)
            assertEquals(Unit, awaitItem())
            expectNoEvents()
        }
        assertNull(celular.sesionLocal.leer())
    }

    @Test
    fun `si eliminar falla no hay aviso para Login`() = runTest(dispatcher) {
        celular.cargar()
        api.alEliminar = { throw errorHttp(503) }

        aviso.avisos.test {
            repositorio.eliminarCuenta()

            expectNoEvents()
        }
    }

    @Test
    fun `eliminar con un 404 cuenta como exito y limpia, la cuenta ya no existe`() = runTest(dispatcher) {
        celular.cargar()
        api.alEliminar = { throw errorHttp(404, "NO_ENCONTRADO") }

        val resultado = repositorio.eliminarCuenta()

        assertTrue(resultado.isSuccess)
        assertNull(celular.sesionLocal.leer())
        assertFalse(celular.quedaAlgoDelAlumno())
    }

    @Test
    fun `reintentar despues de un DELETE cuya respuesta se perdio no falla ni deja datos`() = runTest(dispatcher) {
        celular.cargar()
        // El backend borró la cuenta, pero la respuesta no llegó.
        api.alEliminar = { throw IOException("respuesta perdida") }
        assertTrue(repositorio.eliminarCuenta().exceptionOrNull() is ErrorDePerfil.SinConexion)
        assertTrue(celular.estaTodoIntacto())

        // El reintento recibe 404.
        api.alEliminar = { throw errorHttp(404, "NO_ENCONTRADO") }
        assertTrue(repositorio.eliminarCuenta().isSuccess)

        assertEquals(2, api.eliminaciones)
        assertFalse(celular.quedaAlgoDelAlumno())
    }

    @Test
    fun `eliminar sin red falla con SinConexion y no borra nada ni cierra la sesion`() = runTest(dispatcher) {
        celular.cargar()
        api.alEliminar = { throw IOException("sin red") }

        assertTrue(repositorio.eliminarCuenta().exceptionOrNull() is ErrorDePerfil.SinConexion)

        assertNoTocoNada()
    }

    @Test
    fun `eliminar con un 5xx falla con Servidor y no borra nada ni cierra la sesion`() = runTest(dispatcher) {
        celular.cargar()
        api.alEliminar = { throw errorHttp(503) }

        assertTrue(repositorio.eliminarCuenta().exceptionOrNull() is ErrorDePerfil.Servidor)

        assertNoTocoNada()
    }

    @Test
    fun `eliminar con un 401 falla con SesionInvalida y no borra nada por su cuenta`() = runTest(dispatcher) {
        celular.cargar()
        api.alEliminar = { throw errorHttp(401, "NO_AUTENTICADO") }

        assertTrue(repositorio.eliminarCuenta().exceptionOrNull() is ErrorDePerfil.SesionInvalida)

        assertNoTocoNada()
    }

    @Test
    fun `eliminar sin sesion de alumno falla con SesionInvalida sin llamar al backend`() = runTest(dispatcher) {
        celular.sesionLocal.guardar(sesionGuardada(usuario = usuarioGuardado(rol = "COACH")))

        assertTrue(repositorio.eliminarCuenta().exceptionOrNull() is ErrorDePerfil.SesionInvalida)
        assertEquals(0, api.eliminaciones)
    }

    private suspend fun assertNoTocoNada() {
        assertNotNull(celular.sesionLocal.leer())
        assertTrue(celular.estaTodoIntacto())
        assertTrue(celular.programador.llamadas.isEmpty())
        assertTrue(celular.alarma.llamadas.isEmpty())
    }
}
