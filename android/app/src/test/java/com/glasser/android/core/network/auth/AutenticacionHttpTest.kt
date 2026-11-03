package com.glasser.android.core.network.auth

import com.glasser.android.core.database.DatosLocalesDeUsuarioRoom
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.network.clienteAutenticado
import com.glasser.android.feature.auth.data.LimpiezaAlCerrarSesion
import com.glasser.android.feature.auth.data.SesionRepositoryImpl
import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeAlumnoDao
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeAlimentoDao
import com.glasser.android.testutil.FakeRegistroComidaDao
import com.glasser.android.testutil.FakeRegistroPesoDao
import com.glasser.android.testutil.FakeFotoProgresoDao
import com.glasser.android.testutil.almacenDeFotosDePrueba
import com.glasser.android.testutil.FakePlanAlimentacionDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.sesionGuardada
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * Prueba el interceptor, el Authenticator y el refresh juntos, con OkHttp y Retrofit reales contra
 * un servidor local. El backend simulado acepta solo el access token vigente y rota el refresh.
 */
class AutenticacionHttpTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val servidor = MockWebServer()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private lateinit var sesionLocal: SessionDataStore
    private lateinit var cliente: OkHttpClient

    /** Access token que el backend simulado acepta en `/api/me`. */
    @Volatile
    private var accessValido = "a2"

    /** Respuesta del backend simulado a `/api/auth/refresh`. */
    @Volatile
    private var respuestaRefresh: () -> MockResponse = { exitoRefresh(access = "a2", refresh = "r2") }

    private val refreshRecibidos = CopyOnWriteArrayList<String>()
    private val authorizationRecibidos = CopyOnWriteArrayList<String>()
    private val llamadasMe = AtomicInteger()
    private val lentoRecibida = CountDownLatch(1)
    private val liberarLento = CountDownLatch(1)
    private lateinit var authApi: AuthApi

    @Before
    fun preparar() {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/api/auth/refresh" -> {
                    refreshRecibidos += request.body?.utf8().orEmpty()
                    Thread.sleep(200) // da tiempo a que las demás requests choquen con el 401
                    respuestaRefresh()
                }
                "/api/auth/logout" -> MockResponse.Builder().code(204).build()
                "/api/lento" -> {
                    lentoRecibida.countDown()
                    liberarLento.await(5, TimeUnit.SECONDS)
                    json(200, "{}")
                }
                "/api/me" -> {
                    llamadasMe.incrementAndGet()
                    val authorization = request.headers["Authorization"]
                    authorizationRecibidos += authorization ?: "<sin header>"
                    if (authorization == "Bearer $accessValido") json(200, USUARIO_JSON) else noAutenticado()
                }
                else -> MockResponse.Builder().code(404).build()
            }
        }
        servidor.start()

        sesionLocal = crearSessionDataStore(File(carpeta.root, "sesion.preferences_pb"), scope, Dispatchers.IO)
        val clientePublico = OkHttpClient.Builder().build()
        authApi = Retrofit.Builder()
            .baseUrl(servidor.url("/"))
            .client(clientePublico)
            .addConverterFactory(JSON.asConverterFactory("application/json".toMediaType()))
            .build()
            .create<AuthApi>()
        cliente = clienteAutenticado(
            clientePublico = clientePublico,
            interceptor = AuthInterceptor(sesionLocal),
            authenticator = TokenAuthenticator(RenovadorDeSesion(authApi, sesionLocal)),
        )
    }

    @After
    fun cerrar() {
        liberarLento.countDown()
        servidor.close()
        scope.cancel()
    }

    @Test
    fun `agrega el access token a la request`() {
        guardarSesion(access = "a2", refresh = "r2")

        val codigo = llamarMe()

        assertEquals(200, codigo)
        assertEquals(listOf("Bearer a2"), authorizationRecibidos)
        assertTrue(refreshRecibidos.isEmpty())
    }

    @Test
    fun `sin sesion no agrega el header ni intenta renovar`() {
        val codigo = llamarMe()

        assertEquals(401, codigo)
        assertEquals(listOf("<sin header>"), authorizationRecibidos)
        assertTrue(refreshRecibidos.isEmpty())
    }

    @Test
    fun `ante un 401 renueva y reintenta una vez con el token nuevo`() {
        guardarSesion(access = "a1", refresh = "r1")

        val codigo = llamarMe()

        assertEquals(200, codigo)
        assertEquals(listOf("Bearer a1", "Bearer a2"), authorizationRecibidos)
        assertEquals(1, refreshRecibidos.size)
        assertTrue(refreshRecibidos.single().contains("\"r1\""))
        val guardada = runBlocking { sesionLocal.leer() }
        assertEquals("a2", guardada?.accessToken)
        assertEquals("r2", guardada?.refreshToken)
    }

    @Test
    fun `varias requests con el token vencido disparan un solo refresh y todas reintentan`() {
        guardarSesion(access = "a1", refresh = "r1")
        // Más requests que el máximo por host del dispatcher (5): si el refresh compartiera el
        // dispatcher del cliente autenticado, se trabaría y el latch vencería.
        val cantidad = 8
        val codigos = CopyOnWriteArrayList<Int>()
        val terminadas = CountDownLatch(cantidad)

        repeat(cantidad) {
            cliente.newCall(requestMe()).enqueue(object : Callback {
                override fun onResponse(call: Call, response: Response) {
                    response.use { codigos += it.code }
                    terminadas.countDown()
                }

                override fun onFailure(call: Call, e: IOException) {
                    terminadas.countDown()
                }
            })
        }

        assertTrue("las requests no terminaron", terminadas.await(10, TimeUnit.SECONDS))
        assertEquals(List(cantidad) { 200 }, codigos)
        assertEquals(1, refreshRecibidos.size)
    }

    @Test
    fun `si el backend rechaza el refresh borra la sesion y devuelve el 401 sin reintentar`() {
        guardarSesion(access = "a1", refresh = "r1")
        respuestaRefresh = { json(401, """{"codigo":"SESION_INVALIDA","mensaje":"x","detalles":[]}""") }

        val codigo = llamarMe()

        assertEquals(401, codigo)
        assertEquals(1, llamadasMe.get())
        assertEquals(1, refreshRecibidos.size)
        assertNull(runBlocking { sesionLocal.leer() })
    }

    @Test
    fun `si el token nuevo tambien es rechazado no reintenta de nuevo`() {
        guardarSesion(access = "a1", refresh = "r1")
        accessValido = "ninguno"

        val codigo = llamarMe()

        assertEquals(401, codigo)
        assertEquals(listOf("Bearer a1", "Bearer a2"), authorizationRecibidos)
        assertEquals(1, refreshRecibidos.size)
    }

    @Test
    fun `si el refresh falla en el servidor conserva la sesion`() {
        guardarSesion(access = "a1", refresh = "r1")
        respuestaRefresh = { json(500, """{"codigo":"ERROR_INTERNO","mensaje":"x","detalles":[]}""") }

        val codigo = llamarMe()

        assertEquals(401, codigo)
        assertEquals("r1", runBlocking { sesionLocal.leer() }?.refreshToken)
    }

    @Test
    fun `logout cancela las requests autenticadas en vuelo`() {
        guardarSesion(access = "a2", refresh = "r2")
        val meApi = Retrofit.Builder()
            .baseUrl(servidor.url("/"))
            .client(cliente)
            .addConverterFactory(JSON.asConverterFactory("application/json".toMediaType()))
            .build()
            .create<MeApi>()
        val outboxDao = FakeOutboxDao()
        val entrenamientoDao = FakeEntrenamientoDao(outboxDao)
        val datosLocales = DatosLocalesDeUsuarioRoom(
            TransaccionDirecta(), FakeAlumnoDao(), FakeRutinaDao(), entrenamientoDao, FakeDescansoDao(entrenamientoDao),
            FakePlanAlimentacionDao(), FakeRegistroComidaDao(), FakeAlimentoDao(),
            FakeRegistroPesoDao(), FakeFotoProgresoDao(), almacenDeFotosDePrueba(), com.glasser.android.testutil.FakeLimpiadorDeFotosEnCache(),
            com.glasser.android.testutil.FakeRachaDao(), com.glasser.android.testutil.FakeTableroDao(), com.glasser.android.testutil.FakeResumenSemanalDao(), com.glasser.android.testutil.FakeZonasInformadas(),
        )
        val programador = FakeProgramadorSync()
        val repositorio = SesionRepositoryImpl(
            authApi = authApi,
            meApi = meApi,
            sesionLocal = sesionLocal,
            clienteAutenticado = cliente,
            datosLocales = datosLocales,
            limpieza = LimpiezaAlCerrarSesion(
                sesionLocal, TransaccionDirecta(), datosLocales, programador, FakeAlarmaDeDescanso(), scope,
            ),
            programador = programador,
        )
        val fallo = CountDownLatch(1)
        cliente.newCall(Request.Builder().url(servidor.url("/api/lento")).build()).enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) = response.close()

            override fun onFailure(call: Call, e: IOException) = fallo.countDown()
        })
        assertTrue("la request no llegó al servidor", lentoRecibida.await(5, TimeUnit.SECONDS))

        runBlocking { repositorio.logout() }

        assertTrue("la request en vuelo no se canceló", fallo.await(5, TimeUnit.SECONDS))
        assertNull(runBlocking { sesionLocal.leer() })
    }

    private fun guardarSesion(access: String, refresh: String) = runBlocking {
        sesionLocal.guardar(sesionGuardada(access = access, refresh = refresh))
    }

    private fun requestMe(): Request = Request.Builder().url(servidor.url("/api/me")).build()

    private fun llamarMe(): Int = cliente.newCall(requestMe()).execute().use { it.code }

    private fun json(codigo: Int, cuerpo: String): MockResponse = MockResponse.Builder()
        .code(codigo)
        .setHeader("Content-Type", "application/json")
        .body(cuerpo)
        .build()

    private fun noAutenticado(): MockResponse =
        json(401, """{"codigo":"NO_AUTENTICADO","mensaje":"x","detalles":[]}""")

    private fun exitoRefresh(access: String, refresh: String): MockResponse = json(
        200,
        """{"accessToken":"$access","refreshToken":"$refresh","tipo":"Bearer","expiraEnSegundos":900,"usuario":$USUARIO_JSON}""",
    )

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }

        const val USUARIO_JSON =
            """{"id":"6f1c2a9e-0d4b-4e7a-9c1f-2b3d4e5f6a7b","nombre":"Lucía Pérez","email":"lucia@ejemplo.com","rol":"COACH","coachId":null}"""
    }
}
