package com.glasser.android.feature.progreso.data

import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ResultadoEnvio
import com.glasser.android.core.sync.ResultadoProceso
import com.glasser.android.core.sync.clasificarHttp
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgresoApi
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.errorHttp
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * `PESO_REGISTRADO` y `FOTO_SUBIDA` pasando por la cola real ([ProcesadorOutbox]) con la API falsa (D-129 a
 * D-131): cada código de respuesta, el reintento con el mismo id y el archivo que falta. Al final, la subida
 * contra un servidor local para ver el multipart y el `Content-Length`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ManejadoresDeProgresoTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeProgresoApi()
    private val dao = FakeOutboxDao()
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private val ahora = Instant.parse("2026-10-30T15:00:00Z")
    private val almacen by lazy { AlmacenDeFotos(File(carpeta.root, "progreso")) }
    private val manejadorPeso = ManejadorPesoRegistrado(api, json)
    private val manejadorFoto by lazy { ManejadorFotoSubida(api, almacen, json) }
    private val procesador by lazy {
        ProcesadorOutbox(
            dao = dao,
            sesion = FakeSesionActual(alumnoId = ID_ALUMNO),
            manejadores = setOf(manejadorPeso, manejadorFoto),
            cifrador = cifrador,
            json = json,
            reloj = { ahora },
            io = dispatcher,
        )
    }
    /** Como lo encola el repositorio: cifrada y sin retención. */
    private suspend fun encolar(tipo: String, entidad: String, id: String, payload: String) {
        ColaDeSalida(dao, cifrador).encolar(OutboxEntity.nueva(ID_ALUMNO, tipo, entidad, id, payload, ahora))
    }

    private suspend fun encolarPeso(id: String = PESO, fecha: String = "2026-10-30", decimas: Int = 725) = encolar(
        OperacionDeProgreso.TIPO_PESO_REGISTRADO,
        OperacionDeProgreso.ENTIDAD_PESO,
        id,
        json.encodeToString(PesoRegistradoPayload(fecha, RegistrarPesoRequestDto(id, decimas))),
    )

    private suspend fun encolarFoto(id: String = FOTO, conArchivo: Boolean = true) {
        if (conArchivo) almacen.guardar(id, byteArrayOf(7, 8, 9))
        encolar(
            OperacionDeProgreso.TIPO_FOTO_SUBIDA,
            OperacionDeProgreso.ENTIDAD_FOTO,
            id,
            json.encodeToString(FotoSubidaPayload(id, "2026-10-29")),
        )
    }

    // ---- Peso ----

    @Test
    fun elPesoSeEnviaConLaFechaEnLaRutaYUn2xxBorraLaFila() = runTest(dispatcher) {
        encolarPeso()

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        assertEquals(listOf("2026-10-30" to RegistrarPesoRequestDto(PESO, 725)), api.pesosEnviados.toList())
        assertEquals(emptyList<Any>(), dao.filas())
    }

    @Test
    fun sinConexionSeReintentaYElReintentoMandaElMismoId() = runTest(dispatcher) {
        encolarPeso()
        api.alRegistrarPeso = { _, _ -> throw IOException("sin red") }

        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())
        assertEquals(EstadoOutbox.PENDIENTE, dao.filas().single().estado)
        assertEquals(0, dao.filas().single().intentos)

        // El primer envío llegó pero la respuesta se perdió: el backend responde 200 con el mismo id (D-114).
        api.alRegistrarPeso = { _, _ -> }
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals(listOf(PESO, PESO), api.pesosEnviados.map { it.second.id })
        assertEquals(emptyList<Any>(), dao.filas())
    }

    @Test
    fun unPesoRechazadoQuedaEnErrorYLaColaSigue() = runTest(dispatcher) {
        encolarPeso(id = PESO, fecha = "2026-10-20")
        encolarPeso(id = OTRO_PESO, fecha = "2026-10-30")
        // Fecha fuera de la ventana del backend (D-115): un 400 que reintentar no arregla.
        api.alRegistrarPeso = { _, cuerpo -> if (cuerpo.id == PESO) throw errorHttp(400, "VALIDACION") }

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val fila = dao.filas().single()
        assertEquals(PESO, fila.entidadId)
        assertEquals(EstadoOutbox.ERROR, fila.estado)
        assertEquals("HTTP 400 VALIDACION", fila.ultimoError)
        assertEquals(listOf(PESO, OTRO_PESO), api.pesosEnviados.map { it.second.id })
    }

    @Test
    fun sinConsentimientoElPesoQuedaEnErrorSinTrabarLaCola() = runTest(dispatcher) {
        encolarPeso(id = PESO)
        encolarPeso(id = OTRO_PESO, fecha = "2026-10-29")
        api.alRegistrarPeso = { _, cuerpo -> if (cuerpo.id == PESO) throw errorHttp(409, "CONSENTIMIENTO_REQUERIDO") }

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        assertEquals("HTTP 409 CONSENTIMIENTO_REQUERIDO", dao.filas().single().ultimoError)
        assertEquals(EstadoOutbox.ERROR, dao.filas().single().estado)
    }

    @Test
    fun unErrorDelServidorSeReintentaSumandoAlTope() = runTest(dispatcher) {
        encolarPeso()
        api.alRegistrarPeso = { _, _ -> throw errorHttp(500, "ERROR_INTERNO") }

        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())

        val fila = dao.filas().single()
        assertEquals(EstadoOutbox.PENDIENTE, fila.estado)
        assertEquals(1, fila.intentos)
    }

    // ---- Foto ----

    @Test
    fun laFotoSubeElArchivoGuardadoConSuFechaYUn2xxBorraLaFila() = runTest(dispatcher) {
        encolarFoto()

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val subida = api.subidas.single()
        assertEquals(FOTO, subida.id)
        assertEquals("2026-10-29", subida.fecha)
        assertArrayEquals(byteArrayOf(7, 8, 9), subida.bytes)
        assertEquals(emptyList<Any>(), dao.filas())
        // El archivo queda: la foto se sigue viendo en el celular.
        assertTrue(almacen.archivo(FOTO).isFile)
    }

    @Test
    fun servidorOcupadoSeReintentaConElMismoId() = runTest(dispatcher) {
        encolarFoto()
        api.alSubirFoto = { throw errorHttp(503, "SERVIDOR_OCUPADO") }

        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())
        assertEquals("HTTP 503 SERVIDOR_OCUPADO", dao.filas().single().ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, dao.filas().single().estado)

        api.alSubirFoto = {}
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals(listOf(FOTO, FOTO), api.subidas.map { it.id })
    }

    @Test
    fun siElArchivoYaNoEstaLaFilaPasaAErrorSinIntentarNiGuardarLaRuta() = runTest(dispatcher) {
        encolarFoto(id = FOTO, conArchivo = false)
        encolarFoto(id = OTRA_FOTO)

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val fila = dao.filas().single()
        assertEquals(FOTO, fila.entidadId)
        assertEquals(EstadoOutbox.ERROR, fila.estado)
        assertEquals("ERROR_LOCAL ArchivoDeFotoNoDisponible", fila.ultimoError)
        assertFalse(fila.ultimoError!!.contains(carpeta.root.path))
        assertEquals(listOf(OTRA_FOTO), api.subidas.map { it.id })
    }

    @Test
    fun losRechazosDeLaFotoSonDefinitivos() = runTest(dispatcher) {
        val codigos = listOf(
            400 to "VALIDACION",
            404 to "NO_ENCONTRADO",
            409 to "CONSENTIMIENTO_REQUERIDO",
            409 to "LIMITE_DE_FOTOS",
            411 to "LARGO_REQUERIDO",
            413 to "FOTO_DEMASIADO_GRANDE",
            413 to "CUERPO_DEMASIADO_GRANDE",
        )
        for ((http, codigo) in codigos) {
            assertTrue("$http $codigo", clasificarHttp(http, codigo, manejadorFoto) is ResultadoEnvio.Rechazada)
            assertTrue("$http $codigo", clasificarHttp(http, codigo, manejadorPeso) is ResultadoEnvio.Rechazada)
        }
        assertEquals(
            ResultadoEnvio.Reintentable("HTTP 503 SERVIDOR_OCUPADO", cuentaParaTope = true),
            clasificarHttp(503, "SERVIDOR_OCUPADO", manejadorFoto),
        )
        for (http in listOf(401, 408, 429)) {
            assertEquals(ResultadoEnvio.Reintentable("HTTP $http", cuentaParaTope = false), clasificarHttp(http, null, manejadorFoto))
        }

        encolarFoto()
        api.alSubirFoto = { throw errorHttp(409, "LIMITE_DE_FOTOS") }
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals("HTTP 409 LIMITE_DE_FOTOS", dao.filas().single().ultimoError)
    }

    @Test
    fun laSubidaEsUnMultipartConContentLengthYSinChunked() = runTest(dispatcher) {
        MockWebServer().use { servidor -> subirContraUnServidorLocal(servidor) }
    }

    private suspend fun subirContraUnServidorLocal(servidor: MockWebServer) {
        servidor.enqueue(MockResponse.Builder().code(201).body("""{"id":"$FOTO","fecha":"2026-10-29","creadoEn":"2026-10-30T15:00:00Z"}""").build())
        servidor.start()
        val apiReal = Retrofit.Builder()
            .baseUrl(servidor.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create<ProgresoApi>()
        almacen.guardar(FOTO, byteArrayOf(7, 8, 9))
        val fila = OutboxEntity.nueva(
            ID_ALUMNO,
            OperacionDeProgreso.TIPO_FOTO_SUBIDA,
            OperacionDeProgreso.ENTIDAD_FOTO,
            FOTO,
            json.encodeToString(FotoSubidaPayload(FOTO, "2026-10-29")),
            ahora,
        )

        ManejadorFotoSubida(apiReal, almacen, json).enviar(fila)

        val pedido = servidor.takeRequest()
        assertEquals("PUT", pedido.method)
        assertEquals("/api/alumno/fotos-progreso/$FOTO", pedido.url.encodedPath)
        assertTrue(pedido.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        assertEquals(pedido.body!!.size.toLong(), pedido.headers["Content-Length"]!!.toLong())
        assertNull(pedido.headers["Transfer-Encoding"])
        val cuerpo = pedido.body!!.utf8()
        assertTrue(cuerpo.contains("""name="archivo"; filename="foto.jpg""""))
        assertTrue(cuerpo.contains("Content-Type: image/jpeg"))
        assertTrue(cuerpo.contains("""name="fecha""""))
        assertTrue(cuerpo.contains("2026-10-29"))
    }

    private companion object {
        const val PESO = "0b1c2d3e-4f50-4a6b-8c7d-9e0f1a2b3c4d"
        const val OTRO_PESO = "1c2d3e4f-5061-4b7c-9d8e-0f1a2b3c4d5e"
        const val FOTO = "2d3e4f50-6172-4c8d-8e9f-1a2b3c4d5e6f"
        const val OTRA_FOTO = "3e4f5061-7283-4d9e-9fa0-2b3c4d5e6f70"
    }
}
