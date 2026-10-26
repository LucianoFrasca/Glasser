package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ResultadoEnvio
import com.glasser.android.core.sync.ResultadoProceso
import com.glasser.android.core.sync.clasificarHttp
import com.glasser.android.testutil.FakeEntrenamientoApi
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los tres tipos del entrenamiento pasando por la cola real ([ProcesadorOutbox]) con la API falsa. */
@OptIn(ExperimentalCoroutinesApi::class)
class ManejadoresDeEntrenamientoTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeEntrenamientoApi()
    private val dao = FakeOutboxDao()
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private val creadoEn = Instant.parse("2026-10-24T10:00:00Z")
    private val manejadores = setOf(
        ManejadorEntrenamientoIniciado(api, json),
        ManejadorSerieRegistrada(api, json),
        ManejadorEntrenamientoFinalizado(api, json),
    )
    private val procesador = ProcesadorOutbox(
        dao = dao,
        sesion = FakeSesionActual(alumnoId = ID_ALUMNO),
        manejadores = manejadores,
        cifrador = cifrador,
        json = json,
        reloj = { creadoEn },
        io = dispatcher,
    )

    private val inicio = IniciarEntrenamientoRequestDto(
        id = ENTRENAMIENTO,
        diaRutinaId = "dia-1",
        iniciadoEn = "2026-10-24T09:00:00Z",
    )
    private val serie = RegistrarSerieRequestDto(
        id = SERIE,
        ejercicioId = "ej-press",
        ejercicioRutinaId = "er-press",
        orden = 3,
        pesoCentesimasKg = 6_250,
        repeticiones = 10,
        rir = 2,
        realizadaEn = "2026-10-24T09:10:00.123Z",
    )
    private val fin = FinalizarEntrenamientoRequestDto(finalizadoEn = "2026-10-24T09:55:00Z")

    /** Como lo encola el repositorio: con [ColaDeSalida], así que el payload queda cifrado. */
    private suspend fun encolar(tipo: String, entidad: String, entidadId: String, payload: String): OutboxEntity {
        ColaDeSalida(dao, cifrador).encolar(OutboxEntity.nueva(ID_ALUMNO, tipo, entidad, entidadId, payload, creadoEn))
        return dao.filas().last()
    }

    private suspend fun encolarInicio() = encolar(
        OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_INICIADO,
        OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO,
        ENTRENAMIENTO,
        json.encodeToString(inicio),
    )

    private suspend fun encolarSerie(cuerpo: RegistrarSerieRequestDto = serie) = encolar(
        OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA,
        OperacionDeEntrenamiento.ENTIDAD_SERIE,
        cuerpo.id,
        json.encodeToString(SerieRegistradaPayload(ENTRENAMIENTO, cuerpo)),
    )

    private suspend fun encolarFin() = encolar(
        OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_FINALIZADO,
        OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO,
        ENTRENAMIENTO,
        json.encodeToString(fin),
    )

    @Test
    fun `iniciar manda el cuerpo del contrato a la ruta sin id y con 2xx borra la fila`() = runTest(dispatcher) {
        encolarInicio()

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        assertEquals(listOf(FakeEntrenamientoApi.Pedido(FakeEntrenamientoApi.INICIAR, null, inicio)), api.pedidos)
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `una serie va a la ruta de su sesion con el cuerpo del contrato`() = runTest(dispatcher) {
        encolarSerie()

        procesador.procesar()

        assertEquals(listOf(FakeEntrenamientoApi.Pedido(FakeEntrenamientoApi.REGISTRAR_SERIE, ENTRENAMIENTO, serie)), api.pedidos)
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `una serie sin RIR y de un ejercicio extra manda los dos null`() = runTest(dispatcher) {
        val sinRir = serie.copy(rir = null, ejercicioRutinaId = null)
        encolarSerie(sinRir)

        procesador.procesar()

        assertEquals(sinRir, api.pedidos.single().cuerpo)
    }

    @Test
    fun `lee el payload de una serie tal como queda guardado, con el peso decimal y los null explicitos`() =
        runTest(dispatcher) {
            val payload = """{"entrenamientoId":"$ENTRENAMIENTO","serie":{"id":"$SERIE","ejercicioId":"ej-press",""" +
                """"ejercicioRutinaId":null,"orden":1,"pesoKg":0.05,"repeticiones":12,"rir":null,""" +
                """"realizadaEn":"2026-10-24T09:10:00Z"}}"""
            encolar(OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA, OperacionDeEntrenamiento.ENTIDAD_SERIE, SERIE, payload)

            procesador.procesar()

            val enviado = api.pedidos.single()
            assertEquals(ENTRENAMIENTO, enviado.entrenamientoId)
            assertEquals(
                RegistrarSerieRequestDto(SERIE, "ej-press", null, 1, 5, 12, null, "2026-10-24T09:10:00Z"),
                enviado.cuerpo,
            )
        }

    @Test
    fun `finalizar va a la ruta del entidadId con finalizadoEn`() = runTest(dispatcher) {
        encolarFin()

        procesador.procesar()

        assertEquals(listOf(FakeEntrenamientoApi.Pedido(FakeEntrenamientoApi.FINALIZAR, ENTRENAMIENTO, fin)), api.pedidos)
    }

    @Test
    fun `la sesion, sus series y el cierre salen en el orden en que se encolaron`() = runTest(dispatcher) {
        encolarInicio()
        encolarSerie()
        encolarSerie(serie.copy(id = "serie-2", orden = 4))
        encolarFin()

        procesador.procesar()

        assertEquals(
            listOf(
                FakeEntrenamientoApi.INICIAR,
                FakeEntrenamientoApi.REGISTRAR_SERIE,
                FakeEntrenamientoApi.REGISTRAR_SERIE,
                FakeEntrenamientoApi.FINALIZAR,
            ),
            api.pedidos.map { it.operacion },
        )
    }

    @Test
    fun `ningun manejador toma un 4xx como ya aplicado`() {
        val rechazos = listOf(
            409 to "ORDEN_REPETIDO",
            409 to "ENTRENAMIENTO_FINALIZADO",
            409 to "LIMITE_DE_ENTRENAMIENTOS",
            404 to "NO_ENCONTRADO",
            400 to "VALIDACION",
        )
        for (manejador in manejadores) {
            for ((codigo, codigoApi) in rechazos) {
                assertFalse("${manejador.tipoOperacion} $codigo $codigoApi", manejador.yaAplicada(codigo, codigoApi))
                assertEquals(
                    ResultadoEnvio.Rechazada("HTTP $codigo $codigoApi"),
                    clasificarHttp(codigo, codigoApi, manejador),
                )
            }
        }
    }

    @Test
    fun `una serie con 409 ORDEN_REPETIDO queda en ERROR, no se borra y la cola sigue`() = runTest(dispatcher) {
        val rechazada = encolarSerie()
        encolarFin()
        api.alPedir = { if (it.operacion == FakeEntrenamientoApi.REGISTRAR_SERIE) throw errorHttp(409, "ORDEN_REPETIDO") }

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val guardada = dao.fila(rechazada.seq)
        assertEquals(EstadoOutbox.ERROR, guardada.estado)
        assertEquals("HTTP 409 ORDEN_REPETIDO", guardada.ultimoError)
        assertEquals(listOf(rechazada.seq), dao.filas().map { it.seq })
        assertEquals(FakeEntrenamientoApi.FINALIZAR, api.pedidos.last().operacion)
    }

    @Test
    fun `un reintento despues de una respuesta perdida manda el mismo id y no duplica`() = runTest(dispatcher) {
        encolarInicio()
        encolarSerie()
        // El servidor guardó la serie pero la respuesta no llegó.
        api.alPedir = { if (it.operacion == FakeEntrenamientoApi.REGISTRAR_SERIE) throw IOException("respuesta perdida") }
        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())
        api.alPedir = {}

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        val series = api.pedidos.filter { it.operacion == FakeEntrenamientoApi.REGISTRAR_SERIE }
        assertEquals(2, series.size)
        assertEquals(setOf(serie), series.map { it.cuerpo }.toSet())
        assertEquals(1, api.pedidos.count { it.operacion == FakeEntrenamientoApi.INICIAR })
        assertTrue(dao.filas().isEmpty())
    }

    private companion object {
        const val ENTRENAMIENTO = "0d7f5b8e-3c1a-4b2d-9e6f-1a2b3c4d5e6f"
        const val SERIE = "5e6f7a8b-9c0d-4e1f-8a2b-3c4d5e6f7a8b"
    }
}
