package com.glasser.android.feature.auth.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.testutil.FakeAuthApi
import com.glasser.android.testutil.FakeMeApi
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_USUARIO
import com.glasser.android.testutil.ID_USUARIO
import com.glasser.android.testutil.authResponse
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioDto
import com.glasser.android.testutil.usuarioGuardado
import java.io.File
import java.io.IOException
import java.security.ProviderException
import okhttp3.OkHttpClient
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
class SesionRepositoryImplTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val sesionLocal by lazy {
        crearSessionDataStore(File(carpeta.root, "sesion.preferences_pb"), scope, dispatcher)
    }
    private val authApi = FakeAuthApi()
    private val meApi = FakeMeApi()
    private val repositorio by lazy { SesionRepositoryImpl(authApi, meApi, sesionLocal, OkHttpClient()) }

    private val sesionEsperada = Sesion(
        id = ID_USUARIO,
        nombre = "Lucía Pérez",
        email = "lucia@ejemplo.com",
        rol = Rol.COACH,
        coachId = ID_COACH,
    )

    @After
    fun cerrar() {
        scope.cancel()
    }

    @Test
    fun `login exitoso devuelve la sesion y la guarda con los tokens`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        val resultado = repositorio.login(" lucia@ejemplo.com ", "una-contraseña")

        assertEquals(sesionEsperada, resultado.getOrNull())
        assertEquals("lucia@ejemplo.com", authApi.loginsRecibidos.single().email)
        val guardada = sesionLocal.leer()
        assertEquals("a1", guardada?.accessToken)
        assertEquals("r1", guardada?.refreshToken)
    }

    @Test
    fun `sesionActual emite la sesion al hacer login y null al hacer logout`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        repositorio.sesionActual().test {
            assertNull(awaitItem())

            repositorio.login("lucia@ejemplo.com", "una-contraseña")
            assertEquals(sesionEsperada, awaitItem())

            repositorio.logout()
            assertNull(awaitItem())
        }
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `sesionActual no vuelve a emitir cuando solo rotan los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        repositorio.sesionActual().test {
            assertEquals(sesionEsperada, awaitItem())

            sesionLocal.guardar(sesionGuardada(access = "a2", refresh = "r2"))
            expectNoEvents()
        }
    }

    @Test
    fun `login con credenciales incorrectas da CredencialesInvalidas y no guarda nada`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(401, "CREDENCIALES_INVALIDAS") }

        val error = repositorio.login("lucia@ejemplo.com", "otra").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.CredencialesInvalidas)
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `login con datos invalidos tambien da CredencialesInvalidas`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(400, "VALIDACION") }

        val error = repositorio.login("no-es-un-email", "x").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.CredencialesInvalidas)
    }

    @Test
    fun `login sin red da SinConexion`() = runTest(dispatcher) {
        authApi.alLogin = { throw IOException("sin red") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SinConexion)
    }

    @Test
    fun `login con error del servidor da Inesperado`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(500, "ERROR_INTERNO") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
    }

    @Test
    fun `login con un rol desconocido da Inesperado y no guarda nada`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1", usuario = usuarioDto(rol = "ADMIN")) }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `el error no lleva mensaje ni causa del backend`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(401, "CREDENCIALES_INVALIDAS") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertNull(error?.message)
        assertNull(error?.cause)
    }

    @Test
    fun `sincronizarUsuario actualiza los datos y conserva los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        meApi.alMe = { usuarioDto(nombre = "Lucía P.") }

        val resultado = repositorio.sincronizarUsuario()

        assertEquals(sesionEsperada.copy(nombre = "Lucía P."), resultado.getOrNull())
        val guardada = sesionLocal.leer()
        assertEquals("Lucía P.", guardada?.usuario?.nombre)
        assertEquals("a1", guardada?.accessToken)
        assertEquals("r1", guardada?.refreshToken)
    }

    @Test
    fun `sincronizarUsuario sin sesion da SesionVencida sin llamar a la red`() = runTest(dispatcher) {
        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
        assertEquals(0, meApi.llamadas)
    }

    @Test
    fun `sincronizarUsuario con 401 y la sesion ya cerrada da SesionVencida`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = {
            sesionLocal.borrar() // lo que hace el refresh automático cuando el backend lo rechaza
            throw errorHttp(401, "NO_AUTENTICADO")
        }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
    }

    @Test
    fun `sincronizarUsuario con 401 y la sesion conservada da Inesperado`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = { throw errorHttp(401, "NO_AUTENTICADO") }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
        assertEquals(sesionGuardada(), sesionLocal.leer())
    }

    @Test
    fun `sincronizarUsuario no pisa la sesion de otro usuario que entro durante la llamada`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        val deOtro = sesionGuardada(access = "b1", refresh = "rb1", usuario = usuarioGuardado(id = ID_OTRO_USUARIO))
        meApi.alMe = {
            sesionLocal.borrar() // logout y login de otra cuenta mientras /me estaba en vuelo
            sesionLocal.guardar(deOtro)
            usuarioDto(nombre = "Lucía P.")
        }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
        assertEquals(deOtro, sesionLocal.leer())
    }

    @Test
    fun `logout borra la sesion y pide al backend revocar el refresh`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        repositorio.logout()

        assertNull(sesionLocal.leer())
        assertEquals(listOf("r1"), authApi.logoutsRecibidos)
    }

    @Test
    fun `logout sin red igual borra la sesion local`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alLogout = { throw IOException("sin red") }

        repositorio.logout()

        assertNull(sesionLocal.leer())
    }

    @Test
    fun `logout con error del servidor igual borra la sesion local`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alLogout = { throw errorHttp(500, "ERROR_INTERNO") }

        repositorio.logout()

        assertNull(sesionLocal.leer())
    }

    @Test
    fun `logout sin sesion no llama al backend`() = runTest(dispatcher) {
        repositorio.logout()

        assertTrue(authApi.logoutsRecibidos.isEmpty())
    }

    @Test
    fun `login con el Keystore roto da Inesperado en vez de fallar`() = runTest(dispatcher) {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(carpeta.root, "roto.preferences_pb") },
        )
        val keystoreRoto = SessionDataStore(dataStore, CifradorAesGcm { throw ProviderException("keystore") }, dispatcher)
        val conKeystoreRoto = SesionRepositoryImpl(authApi, meApi, keystoreRoto, OkHttpClient())
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        val error = conKeystoreRoto.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
    }

    @Test
    fun `sincronizarUsuario sin red da SinConexion y conserva la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = { throw IOException("sin red") }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SinConexion)
        assertEquals(sesionGuardada(), sesionLocal.leer())
    }
}
