package com.glasser.android.core.sync

import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProcesadorOutboxTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val dao = FakeOutboxDao()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val manejador = ManejadorDePrueba()
    private val procesador = ProcesadorOutbox(dao, sesion, setOf(manejador), Json, dispatcher)

    private fun encolar(entidadId: String, alumnoId: String = ID_ALUMNO, tipo: String = TIPO): OutboxEntity =
        dao.agregar(
            OutboxEntity.nueva(
                alumnoId = alumnoId,
                tipoOperacion = tipo,
                entidad = "PRUEBA",
                entidadId = entidadId,
                payload = """{"id":"$entidadId"}""",
                creadoEn = Instant.parse("2026-10-23T10:00:00Z"),
            ),
        )

    @Test
    fun `con 2xx borra la fila y termina`() = runTest(dispatcher) {
        encolar("e-1")

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertEquals(listOf("e-1"), manejador.enviadas.map { it.entidadId })
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `envia las pendientes en orden FIFO`() = runTest(dispatcher) {
        encolar("padre")
        encolar("hija-1")
        encolar("hija-2")

        procesador.procesar()

        assertEquals(listOf("padre", "hija-1", "hija-2"), manejador.enviadas.map { it.entidadId })
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `sin conexion la fila queda pendiente con un intento y se pide reintentar`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw IOException("sin red") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.REINTENTAR, resultado)
        val guardada = dao.fila(fila.seq)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
        assertEquals(1, guardada.intentos)
        assertEquals(MOTIVO_SIN_CONEXION, guardada.ultimoError)
    }

    @Test
    fun `5xx, 408, 429 y 409 CONFLICTO_CONCURRENCIA se reintentan sin marcar ERROR`() = runTest(dispatcher) {
        val casos = listOf(500 to "ERROR_INTERNO", 503 to "ERROR", 408 to "ERROR", 429 to "ERROR", 409 to "CONFLICTO_CONCURRENCIA")
        for ((codigo, codigoApi) in casos) {
            val dao = FakeOutboxDao()
            val manejador = ManejadorDePrueba().apply { alEnviar = { throw errorHttp(codigo, codigoApi) } }
            val procesador = ProcesadorOutbox(dao, sesion, setOf(manejador), Json, dispatcher)
            val fila = dao.agregar(OutboxEntity.nueva(ID_ALUMNO, TIPO, "PRUEBA", "e-1", "{}", Instant.EPOCH))

            val resultado = procesador.procesar()

            assertEquals("HTTP $codigo", ResultadoProceso.REINTENTAR, resultado)
            val guardada = dao.fila(fila.seq)
            assertEquals("HTTP $codigo", EstadoOutbox.PENDIENTE, guardada.estado)
            assertEquals("HTTP $codigo $codigoApi", guardada.ultimoError)
        }
    }

    @Test
    fun `una fila reintentable al frente detiene la cola y no se envian las siguientes`() = runTest(dispatcher) {
        val padre = encolar("padre")
        val hija = encolar("hija")
        manejador.alEnviar = { if (it.entidadId == "padre") throw errorHttp(503, "ERROR") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.REINTENTAR, resultado)
        assertEquals(listOf("padre"), manejador.enviadas.map { it.entidadId })
        assertEquals(EstadoOutbox.PENDIENTE, dao.fila(padre.seq).estado)
        assertEquals(0, dao.fila(hija.seq).intentos)
    }

    @Test
    fun `401 tras el refresh fallido no marca ERROR y la cola espera`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        encolar("e-2")
        manejador.alEnviar = { throw errorHttp(401, "NO_AUTENTICADO") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.REINTENTAR, resultado)
        assertEquals(EstadoOutbox.PENDIENTE, dao.fila(fila.seq).estado)
        assertEquals(1, manejador.enviadas.size)
    }

    @Test
    fun `400, 404, 411, 413 y 409 con otro codigo pasan a ERROR, no se borran y la cola sigue`() = runTest(dispatcher) {
        val casos = listOf(400 to "VALIDACION", 404 to "NO_ENCONTRADO", 411 to "LARGO_REQUERIDO", 413 to "CUERPO_DEMASIADO_GRANDE", 409 to "ORDEN_REPETIDO")
        for ((codigo, codigoApi) in casos) {
            val dao = FakeOutboxDao()
            val manejador = ManejadorDePrueba().apply { alEnviar = { if (it.entidadId == "rechazada") throw errorHttp(codigo, codigoApi) } }
            val procesador = ProcesadorOutbox(dao, sesion, setOf(manejador), Json, dispatcher)
            val rechazada = dao.agregar(OutboxEntity.nueva(ID_ALUMNO, TIPO, "PRUEBA", "rechazada", "{}", Instant.EPOCH))
            dao.agregar(OutboxEntity.nueva(ID_ALUMNO, TIPO, "PRUEBA", "siguiente", "{}", Instant.EPOCH))

            val resultado = procesador.procesar()

            assertEquals("HTTP $codigo", ResultadoProceso.TERMINADO, resultado)
            val guardada = dao.fila(rechazada.seq)
            assertEquals("HTTP $codigo", EstadoOutbox.ERROR, guardada.estado)
            assertEquals("HTTP $codigo $codigoApi", guardada.ultimoError)
            assertEquals(1, guardada.intentos)
            // La siguiente se envió y se borró: solo queda la rechazada.
            assertEquals(listOf("rechazada", "siguiente"), manejador.enviadas.map { it.entidadId })
            assertEquals(listOf(rechazada.seq), dao.filas().map { it.seq })
        }
    }

    @Test
    fun `el motivo guardado es un codigo tecnico, nunca el mensaje del backend`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw errorHttp(400, "VALIDACION") }

        procesador.procesar()

        val motivo = dao.fila(fila.seq).ultimoError.orEmpty()
        assertEquals("HTTP 400 VALIDACION", motivo)
        assertFalse(motivo.contains("Mensaje del backend"))
    }

    @Test
    fun `una fila en ERROR no se vuelve a enviar`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw errorHttp(400, "VALIDACION") }
        procesador.procesar()
        manejador.alEnviar = {}

        procesador.procesar()

        assertEquals(1, manejador.enviadas.size)
        assertEquals(EstadoOutbox.ERROR, dao.fila(fila.seq).estado)
    }

    @Test
    fun `solo envia las filas del alumno de la sesion y deja intactas las de otro`() = runTest(dispatcher) {
        val ajena = encolar("de-otro", alumnoId = ID_OTRO_ALUMNO)
        encolar("propia")

        procesador.procesar()

        assertEquals(listOf("propia"), manejador.enviadas.map { it.entidadId })
        assertEquals(listOf(ajena), dao.filas())
    }

    @Test
    fun `sin sesion de alumno no envia nada`() = runTest(dispatcher) {
        encolar("e-1")
        sesion.establecer(coachId = "coach-1", alumnoId = null)

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertTrue(manejador.enviadas.isEmpty())
        assertEquals(1, dao.filas().size)
    }

    @Test
    fun `si la sesion cambia durante el envio no sigue con la cola`() = runTest(dispatcher) {
        encolar("e-1")
        encolar("e-2")
        // Logout y login de otra cuenta mientras se enviaba la primera.
        manejador.alEnviar = { sesion.establecer(alumnoId = ID_OTRO_ALUMNO) }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertEquals(listOf("e-1"), manejador.enviadas.map { it.entidadId })
        assertEquals(listOf("e-2"), dao.filas().map { it.entidadId })
    }

    @Test
    fun `un tipo sin manejador pasa a ERROR y la cola sigue`() = runTest(dispatcher) {
        val desconocida = encolar("e-1", tipo = "TIPO_FUTURO")
        encolar("e-2")

        procesador.procesar()

        assertEquals(EstadoOutbox.ERROR, dao.fila(desconocida.seq).estado)
        assertEquals(MOTIVO_TIPO_DESCONOCIDO, dao.fila(desconocida.seq).ultimoError)
        assertEquals(listOf("e-2"), manejador.enviadas.map { it.entidadId })
    }

    @Test
    fun `un payload ilegible pasa a ERROR en vez de trabar la cola`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw SerializationException("payload roto") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertEquals(EstadoOutbox.ERROR, dao.fila(fila.seq).estado)
        assertEquals(MOTIVO_JSON_INVALIDO, dao.fila(fila.seq).ultimoError)
    }

    @Test
    fun `un error que el manejador reconoce como ya aplicado borra la fila`() = runTest(dispatcher) {
        encolar("e-1")
        manejador.yaAplicadaSi = { codigo, codigoApi -> codigo == 409 && codigoApi == "YA_EXISTE" }
        manejador.alEnviar = { throw errorHttp(409, "YA_EXISTE") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `un reintento despues de una respuesta perdida reenvia la misma fila y no duplica`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        // El servidor la guardó, pero la respuesta no llegó.
        manejador.alEnviar = { throw IOException("respuesta perdida") }
        assertEquals(ResultadoProceso.REINTENTAR, procesador.procesar())
        manejador.alEnviar = {}

        assertEquals(ResultadoProceso.TERMINADO, procesador.procesar())

        // Las dos veces salió la misma fila, con el mismo id de entidad (la clave de idempotencia) y
        // el mismo payload; no se creó ninguna fila nueva.
        assertEquals(2, manejador.enviadas.size)
        assertEquals(setOf(fila.id), manejador.enviadas.map { it.id }.toSet())
        assertEquals(setOf("e-1"), manejador.enviadas.map { it.entidadId }.toSet())
        assertEquals(setOf(fila.payload), manejador.enviadas.map { it.payload }.toSet())
        assertTrue(dao.filas().isEmpty())
    }

    private class ManejadorDePrueba : ManejadorDeOperacion {
        override val tipoOperacion: String = TIPO
        val enviadas = CopyOnWriteArrayList<OutboxEntity>()
        var alEnviar: suspend (OutboxEntity) -> Unit = {}
        var yaAplicadaSi: (Int, String?) -> Boolean = { _, _ -> false }

        override suspend fun enviar(fila: OutboxEntity) {
            enviadas += fila
            alEnviar(fila)
        }

        override fun yaAplicada(codigoHttp: Int, codigoApi: String?): Boolean = yaAplicadaSi(codigoHttp, codigoApi)
    }

    private companion object {
        const val TIPO = "OPERACION_DE_PRUEBA"
    }
}
