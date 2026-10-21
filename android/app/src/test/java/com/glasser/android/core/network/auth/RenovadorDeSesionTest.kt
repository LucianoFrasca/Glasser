package com.glasser.android.core.network.auth

import com.glasser.android.testutil.FakeAuthApi
import com.glasser.android.testutil.ID_OTRO_USUARIO
import com.glasser.android.testutil.authResponse
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioGuardado
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RenovadorDeSesionTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val sesionLocal by lazy {
        crearSessionDataStore(File(carpeta.root, "sesion.preferences_pb"), scope, dispatcher)
    }
    private val authApi = FakeAuthApi()
    private val renovador by lazy { RenovadorDeSesion(authApi, sesionLocal) }

    @After
    fun cerrar() {
        scope.cancel()
    }

    @Test
    fun `si el token rechazado es el actual renueva y guarda el par nuevo`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { authResponse(access = "a2", refresh = "r2") }

        val token = renovador.tokenParaReintentar("a1")

        assertEquals("a2", token)
        assertEquals(listOf("r1"), authApi.refreshRecibidos)
        val guardada = sesionLocal.leer()
        assertEquals("a2", guardada?.accessToken)
        assertEquals("r2", guardada?.refreshToken) // el refresh rotado reemplaza al anterior
    }

    @Test
    fun `si otra request ya renovo devuelve el token actual sin volver a renovar`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { authResponse(access = "a2", refresh = "r2") }
        renovador.tokenParaReintentar("a1") // la primera request con a1 renueva

        val token = renovador.tokenParaReintentar("a1") // la segunda llega después

        assertEquals("a2", token)
        assertEquals(1, authApi.refreshRecibidos.size)
    }

    @Test
    fun `si la sesion cambio por un logout y otro login no reintenta con el token del otro`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        // Mientras la request con a1 estaba en vuelo, el usuario cerró sesión y entró otro.
        sesionLocal.borrar()
        sesionLocal.guardar(
            sesionGuardada(access = "b1", refresh = "rb1", usuario = usuarioGuardado(id = ID_OTRO_USUARIO)),
        )

        assertNull(renovador.tokenParaReintentar("a1"))
        assertTrue(authApi.refreshRecibidos.isEmpty())
    }

    @Test
    fun `una request que salio sin token no se reintenta con una sesion posterior`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        assertNull(renovador.tokenParaReintentar(null))
    }

    @Test
    fun `un 429 del refresh conserva la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { throw errorHttp(429, "DEMASIADAS_SOLICITUDES") }

        assertNull(renovador.tokenParaReintentar("a1"))
        assertEquals(sesionGuardada(access = "a1", refresh = "r1"), sesionLocal.leer())
    }

    @Test
    fun `sin sesion no renueva`() = runTest(dispatcher) {
        assertNull(renovador.tokenParaReintentar("a1"))
        assertTrue(authApi.refreshRecibidos.isEmpty())
    }

    @Test
    fun `si el backend rechaza el refresh borra la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { throw errorHttp(401, "SESION_INVALIDA") }

        assertNull(renovador.tokenParaReintentar("a1"))
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `sin red conserva la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { throw IOException("sin red") }

        assertNull(renovador.tokenParaReintentar("a1"))
        assertEquals(sesionGuardada(access = "a1", refresh = "r1"), sesionLocal.leer())
    }

    @Test
    fun `un error del servidor conserva la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = { throw errorHttp(503) }

        assertNull(renovador.tokenParaReintentar("a1"))
        assertEquals(sesionGuardada(access = "a1", refresh = "r1"), sesionLocal.leer())
    }

    @Test
    fun `un logout durante el refresh no revive la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alRefresh = {
            sesionLocal.borrar() // el usuario cierra sesión mientras el refresh está en vuelo
            authResponse(access = "a2", refresh = "r2")
        }

        assertNull(renovador.tokenParaReintentar("a1"))
        assertNull(sesionLocal.leer())
    }
}
