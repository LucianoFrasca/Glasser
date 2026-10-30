package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ResultadoEnvio
import com.glasser.android.core.sync.ResultadoProceso
import com.glasser.android.core.sync.clasificarHttp
import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeRegistroComidaApi
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `COMIDA_REGISTRADA` pasando por la cola real ([ProcesadorOutbox]) con la API falsa (D-103). */
@OptIn(ExperimentalCoroutinesApi::class)
class ManejadorComidaRegistradaTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeRegistroComidaApi()
    private val dao = FakeOutboxDao()
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private val creadoEn = Instant.parse("2026-10-28T15:00:00Z")
    private var ahora = creadoEn + Duration.ofSeconds(12)
    private val manejador = ManejadorComidaRegistrada(api, json)
    private val procesador = ProcesadorOutbox(
        dao = dao,
        sesion = FakeSesionActual(alumnoId = ID_ALUMNO),
        manejadores = setOf(manejador),
        cifrador = cifrador,
        json = json,
        reloj = { ahora },
        io = dispatcher,
    )

    /** Como lo encola el repositorio: cifrada y retenida para deshacer. */
    private suspend fun encolar(cuerpo: RegistrarComidaRequestDto): OutboxEntity {
        ColaDeSalida(dao, cifrador).encolar(
            OutboxEntity.nueva(
                alumnoId = ID_ALUMNO,
                tipoOperacion = OperacionDeNutricion.TIPO_COMIDA_REGISTRADA,
                entidad = OperacionDeNutricion.ENTIDAD_COMIDA,
                entidadId = cuerpo.id,
                payload = json.encodeToString(cuerpo),
                creadoEn = creadoEn,
                elegibleDesde = elegibleDesdeParaDeshacer(creadoEn),
            ),
        )
        return dao.filas().last()
    }

    private fun cuerpo(
        id: String = REGISTRO,
        modalidad: String = "PLAN_COMPLETO",
        alimentos: List<AlimentoConsumidoRequestDto>? = null,
        descripcion: String? = null,
    ) = RegistrarComidaRequestDto(id, COMIDA, "2026-10-28", modalidad, alimentos, descripcion)

    @Test
    fun cadaModalidadMandaElCuerpoExacto() {
        assertEquals(
            """{"id":"$REGISTRO","comidaPlanificadaId":"$COMIDA","fecha":"2026-10-28","modalidad":"PLAN_COMPLETO","alimentos":null,"descripcion":null}""",
            json.encodeToString(cuerpo()),
        )
        assertEquals(
            """{"id":"$REGISTRO","comidaPlanificadaId":"$COMIDA","fecha":"2026-10-28","modalidad":"EDITADO",""" +
                """"alimentos":[{"alimentoId":"a-1","porcionId":"p-1","cantidad":1.50},{"alimentoId":"a-2","porcionId":"p-2","cantidad":0.05}],""" +
                """"descripcion":null}""",
            json.encodeToString(
                cuerpo(modalidad = "EDITADO", alimentos = listOf(AlimentoConsumidoRequestDto("a-1", "p-1", 150), AlimentoConsumidoRequestDto("a-2", "p-2", 5))),
            ),
        )
        assertEquals(
            """{"id":"$REGISTRO","comidaPlanificadaId":"$COMIDA","fecha":"2026-10-28","modalidad":"REEMPLAZADO",""" +
                """"alimentos":[{"alimentoId":"a-3","porcionId":"p-3","cantidad":9999.99}],"descripcion":null}""",
            json.encodeToString(cuerpo(modalidad = "REEMPLAZADO", alimentos = listOf(AlimentoConsumidoRequestDto("a-3", "p-3", 999_999)))),
        )
        assertEquals(
            """{"id":"$REGISTRO","comidaPlanificadaId":"$COMIDA","fecha":"2026-10-28","modalidad":"LIBRE","alimentos":null,"descripcion":"Pizza"}""",
            json.encodeToString(cuerpo(modalidad = "LIBRE", descripcion = "Pizza")),
        )
    }

    @Test
    fun laColaEnviaElPayloadDescifradoYBorraLaFilaConUn2xx() = runTest(dispatcher) {
        val enviado = cuerpo(modalidad = "EDITADO", alimentos = listOf(AlimentoConsumidoRequestDto("a-1", "p-1", 150)))
        encolar(enviado)

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        assertEquals(listOf(enviado), api.pedidos.toList())
        assertEquals(emptyList<Any>(), dao.filas())
    }

    @Test
    fun mientrasEstaRetenidaNoSeEnvia() = runTest(dispatcher) {
        encolar(cuerpo())
        ahora = creadoEn + Duration.ofSeconds(5)

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Esperar(creadoEn + Duration.ofSeconds(11)), resultado)
        assertEquals(emptyList<Any>(), api.pedidos.toList())
    }

    @Test
    fun sinConexionSeReintentaYElReintentoMandaElMismoId() = runTest(dispatcher) {
        encolar(cuerpo())
        api.alPedir = { throw IOException("sin red") }

        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())
        assertEquals(EstadoOutbox.PENDIENTE, dao.filas().single().estado)

        // El primer envío llegó pero la respuesta se perdió: el backend responde 200 con el mismo id.
        api.alPedir = {}
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals(listOf(REGISTRO, REGISTRO), api.pedidos.map { it.id })
        assertEquals(emptyList<Any>(), dao.filas())
    }

    @Test
    fun unRechazoDefinitivoDejaLaFilaEnErrorYSigueConLaSiguiente() = runTest(dispatcher) {
        encolar(cuerpo(id = REGISTRO))
        encolar(cuerpo(id = OTRO_REGISTRO))
        api.alPedir = { if (it.id == REGISTRO) throw errorHttp(409, "COMIDA_YA_REGISTRADA") }

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val fila = dao.filas().single()
        assertEquals(REGISTRO, fila.entidadId)
        assertEquals(EstadoOutbox.ERROR, fila.estado)
        assertEquals("HTTP 409 COMIDA_YA_REGISTRADA", fila.ultimoError)
        assertEquals(listOf(REGISTRO, OTRO_REGISTRO), api.pedidos.map { it.id })
    }

    @Test
    fun losConflictosDelRegistroDeComidasSeClasificanComoElBackend() {
        // La comida de ese día entró con otro id y el tope de la fecha: rechazos de verdad, nunca "ya aplicada".
        assertTrue(clasificarHttp(409, "COMIDA_YA_REGISTRADA", manejador) is ResultadoEnvio.Rechazada)
        assertTrue(clasificarHttp(409, "LIMITE_DE_REGISTROS_DE_COMIDA", manejador) is ResultadoEnvio.Rechazada)
        // Otro pedido tenía el lock del alumno: se reintenta sin sumar al tope.
        assertEquals(
            ResultadoEnvio.Reintentable("HTTP 409 CONFLICTO_CONCURRENCIA", cuentaParaTope = false),
            clasificarHttp(409, "CONFLICTO_CONCURRENCIA", manejador),
        )
        assertTrue(clasificarHttp(400, "VALIDACION", manejador) is ResultadoEnvio.Rechazada)
        assertTrue(clasificarHttp(404, "NO_ENCONTRADO", manejador) is ResultadoEnvio.Rechazada)
        for (codigo in listOf(401, 408, 429)) {
            assertEquals(ResultadoEnvio.Reintentable("HTTP $codigo", cuentaParaTope = false), clasificarHttp(codigo, null, manejador))
        }
        assertEquals(ResultadoEnvio.Reintentable("HTTP 503", cuentaParaTope = true), clasificarHttp(503, null, manejador))
    }

    private companion object {
        const val REGISTRO = "0b1c2d3e-4f50-4a6b-8c7d-9e0f1a2b3c4d"
        const val OTRO_REGISTRO = "1c2d3e4f-5061-4b7c-9d8e-0f1a2b3c4d5e"
        const val COMIDA = "c-almuerzo"
    }
}
