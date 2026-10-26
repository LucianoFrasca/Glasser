package com.glasser.android.feature.entrenamiento.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** [EntrenamientoApi] con Retrofit y OkHttp reales contra un servidor local: método, ruta y cuerpo del contrato. */
class EntrenamientoApiTest {

    private val servidor = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var api: EntrenamientoApi

    @Before
    fun preparar() {
        servidor.start()
        api = Retrofit.Builder()
            .baseUrl(servidor.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create()
    }

    @After
    fun cerrar() {
        servidor.close()
    }

    private fun respuesta(codigo: Int, cuerpo: String): MockResponse = MockResponse.Builder()
        .code(codigo)
        .addHeader("Content-Type", "application/json")
        .body(cuerpo)
        .build()

    private fun recibido(): RecordedRequest = requireNotNull(servidor.takeRequest(5, TimeUnit.SECONDS))

    private fun cuerpo(pedido: RecordedRequest): JsonObject = json.parseToJsonElement(pedido.body!!.utf8()).jsonObject

    @Test
    fun `iniciar hace POST a api alumno entrenamientos con el cuerpo del contrato`() = runBlocking {
        // El 201 trae la sesión, que no se lee.
        servidor.enqueue(respuesta(201, """{"id":"e-1","estado":"EN_CURSO","series":[]}"""))

        api.iniciar(IniciarEntrenamientoRequestDto("e-1", "d-1", "2026-10-24T10:00:00Z"))

        val pedido = recibido()
        assertEquals("POST", pedido.method)
        assertEquals("/api/alumno/entrenamientos", pedido.url.encodedPath)
        assertEquals(json.parseToJsonElement("""{"id":"e-1","diaRutinaId":"d-1","iniciadoEn":"2026-10-24T10:00:00Z"}"""), cuerpo(pedido))
    }

    @Test
    fun `registrar una serie va a la ruta de la sesion con el peso decimal`() = runBlocking {
        servidor.enqueue(respuesta(200, """{"id":"s-1","pesoKg":62.50}"""))

        api.registrarSerie("e-1", RegistrarSerieRequestDto("s-1", "ej-1", null, 2, 6_250, 8, null, "2026-10-24T10:05:00Z"))

        val pedido = recibido()
        assertEquals("POST", pedido.method)
        assertEquals("/api/alumno/entrenamientos/e-1/series", pedido.url.encodedPath)
        assertEquals(
            """{"id":"s-1","ejercicioId":"ej-1","ejercicioRutinaId":null,"orden":2,"pesoKg":62.50,"repeticiones":8,""" +
                """"rir":null,"realizadaEn":"2026-10-24T10:05:00Z"}""",
            pedido.body!!.utf8(),
        )
    }

    @Test
    fun `finalizar va a la ruta de la sesion con finalizadoEn`() = runBlocking {
        servidor.enqueue(respuesta(200, """{"id":"e-1","estado":"FINALIZADO"}"""))

        api.finalizar("e-1", FinalizarEntrenamientoRequestDto("2026-10-24T11:00:00Z"))

        val pedido = recibido()
        assertEquals("POST", pedido.method)
        assertEquals("/api/alumno/entrenamientos/e-1/finalizar", pedido.url.encodedPath)
        assertEquals(json.parseToJsonElement("""{"finalizadoEn":"2026-10-24T11:00:00Z"}"""), cuerpo(pedido))
    }

    @Test
    fun `un 2xx con un cuerpo que no se podria leer igual termina bien`() = runBlocking {
        servidor.enqueue(respuesta(201, "esto no es JSON"))

        api.iniciar(IniciarEntrenamientoRequestDto("e-1", "d-1", "2026-10-24T10:00:00Z"))
    }

    @Test
    fun `un codigo no exitoso tira HttpException para que lo clasifique la cola`() {
        servidor.enqueue(respuesta(409, """{"codigo":"ORDEN_REPETIDO","mensaje":"x","detalles":[]}"""))

        val error = assertThrows(HttpException::class.java) {
            runBlocking {
                api.registrarSerie("e-1", RegistrarSerieRequestDto("s-1", "ej-1", "er-1", 1, 0, 1, 0, "2026-10-24T10:05:00Z"))
            }
        }

        assertEquals(409, error.code())
    }
}
