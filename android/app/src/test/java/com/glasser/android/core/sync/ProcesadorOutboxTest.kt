package com.glasser.android.core.sync

import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.claveDePrueba
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.security.ProviderException
import java.time.Duration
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
    private val cifrador = cifradorDeColaDePrueba()
    private val creadoEn = Instant.parse("2026-10-23T10:00:00Z")
    private var ahora = creadoEn
    private val procesador = crearProcesador(dao, manejador)

    private fun crearProcesador(
        dao: FakeOutboxDao,
        manejador: ManejadorDeOperacion,
        cifrador: CifradorDeCola = this.cifrador,
    ) = ProcesadorOutbox(dao, sesion, setOf(manejador), cifrador, Json, { ahora }, dispatcher)

    /** Agrega [fila] como la escribe [ColaDeSalida]: con el payload cifrado (una fila sin cifrar no se lee, D-80). */
    private fun agregar(fila: OutboxEntity, en: FakeOutboxDao = dao): OutboxEntity = en.agregar(cifrador.cifrar(fila))

    private fun encolar(
        entidadId: String,
        alumnoId: String = ID_ALUMNO,
        tipo: String = TIPO,
        payload: String = """{"id":"$entidadId"}""",
    ): OutboxEntity = agregar(nueva(entidadId, alumnoId, tipo, payload), dao)

    private fun nueva(
        entidadId: String,
        alumnoId: String = ID_ALUMNO,
        tipo: String = TIPO,
        payload: String = """{"id":"$entidadId"}""",
    ) = OutboxEntity.nueva(
        alumnoId = alumnoId,
        tipoOperacion = tipo,
        entidad = "PRUEBA",
        entidadId = entidadId,
        payload = payload,
        creadoEn = creadoEn,
    )

    @Test
    fun `con 2xx borra la fila y termina`() = runTest(dispatcher) {
        encolar("e-1")

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Terminado, resultado)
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
    fun `sin conexion la fila queda pendiente sin sumar intentos y se pide reintentar`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw IOException("sin red") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Reintentar, resultado)
        val guardada = dao.fila(fila.seq)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
        assertEquals(0, guardada.intentos)
        assertEquals(MOTIVO_SIN_CONEXION, guardada.ultimoError)
    }

    @Test
    fun `5xx, 408, 429 y 409 CONFLICTO_CONCURRENCIA se reintentan sin marcar ERROR`() = runTest(dispatcher) {
        // Solo el 5xx suma un intento para el tope (D-75).
        val casos = listOf(
            Triple(500, "ERROR_INTERNO", 1),
            Triple(503, "ERROR", 1),
            Triple(408, "ERROR", 0),
            Triple(429, "ERROR", 0),
            Triple(409, "CONFLICTO_CONCURRENCIA", 0),
        )
        for ((codigo, codigoApi, intentos) in casos) {
            val dao = FakeOutboxDao()
            val manejador = ManejadorDePrueba().apply { alEnviar = { throw errorHttp(codigo, codigoApi) } }
            val procesador = crearProcesador(dao, manejador)
            val fila = agregar(nueva("e-1"), dao)

            val resultado = procesador.procesar()

            assertEquals("HTTP $codigo", ResultadoProceso.Reintentar, resultado)
            val guardada = dao.fila(fila.seq)
            assertEquals("HTTP $codigo", EstadoOutbox.PENDIENTE, guardada.estado)
            assertEquals("HTTP $codigo $codigoApi", guardada.ultimoError)
            assertEquals("HTTP $codigo", intentos, guardada.intentos)
        }
    }

    @Test
    fun `una fila reintentable al frente detiene la cola y no se envian las siguientes`() = runTest(dispatcher) {
        val padre = encolar("padre")
        val hija = encolar("hija")
        manejador.alEnviar = { if (it.entidadId == "padre") throw errorHttp(503, "ERROR") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Reintentar, resultado)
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

        assertEquals(ResultadoProceso.Reintentar, resultado)
        assertEquals(EstadoOutbox.PENDIENTE, dao.fila(fila.seq).estado)
        assertEquals(0, dao.fila(fila.seq).intentos)
        assertEquals(1, manejador.enviadas.size)
    }

    @Test
    fun `400, 404, 411, 413 y 409 con otro codigo pasan a ERROR, no se borran y la cola sigue`() = runTest(dispatcher) {
        val casos = listOf(400 to "VALIDACION", 404 to "NO_ENCONTRADO", 411 to "LARGO_REQUERIDO", 413 to "CUERPO_DEMASIADO_GRANDE", 409 to "ORDEN_REPETIDO")
        for ((codigo, codigoApi) in casos) {
            val dao = FakeOutboxDao()
            val manejador = ManejadorDePrueba().apply { alEnviar = { if (it.entidadId == "rechazada") throw errorHttp(codigo, codigoApi) } }
            val procesador = crearProcesador(dao, manejador)
            val rechazada = agregar(nueva("rechazada"), dao)
            agregar(nueva("siguiente"), dao)

            val resultado = procesador.procesar()

            assertEquals("HTTP $codigo", ResultadoProceso.Terminado, resultado)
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
    fun `un codigo del backend que no tiene forma de codigo tecnico no se guarda`() = runTest(dispatcher) {
        val invalidos = listOf("con espacios", "minusculas", "ÑANDÚ", "A".repeat(65), "", "ERROR-CON-GUION")
        for (codigoApi in invalidos + listOf("A".repeat(64))) {
            for (codigo in listOf(400, 503)) {
                val dao = FakeOutboxDao()
                val manejador = ManejadorDePrueba().apply { alEnviar = { throw errorHttp(codigo, codigoApi) } }
                val fila = agregar(nueva("e-1"), dao)

                crearProcesador(dao, manejador).procesar()

                val esperado = if (codigoApi in invalidos) "HTTP $codigo" else "HTTP $codigo $codigoApi"
                assertEquals("'$codigoApi' con $codigo", esperado, dao.fila(fila.seq).ultimoError)
            }
        }
    }

    @Test
    fun `un codigo invalido nunca se toma como CONFLICTO_CONCURRENCIA ni como ya aplicado`() {
        val manejador = ManejadorDePrueba().apply { yaAplicadaSi = { _, codigoApi -> codigoApi != null } }

        assertEquals(ResultadoEnvio.Rechazada("HTTP 409"), clasificarHttp(409, "conflicto concurrencia", manejador))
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

        assertEquals(ResultadoProceso.Terminado, resultado)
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

        assertEquals(ResultadoProceso.Terminado, resultado)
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

        assertEquals(ResultadoProceso.Terminado, resultado)
        assertEquals(EstadoOutbox.ERROR, dao.fila(fila.seq).estado)
        assertEquals(MOTIVO_JSON_INVALIDO, dao.fila(fila.seq).ultimoError)
    }

    @Test
    fun `un error que el manejador reconoce como ya aplicado borra la fila`() = runTest(dispatcher) {
        encolar("e-1")
        manejador.yaAplicadaSi = { codigo, codigoApi -> codigo == 409 && codigoApi == "YA_EXISTE" }
        manejador.alEnviar = { throw errorHttp(409, "YA_EXISTE") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Terminado, resultado)
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `un reintento despues de una respuesta perdida reenvia la misma fila y no duplica`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        // El servidor la guardó, pero la respuesta no llegó.
        manejador.alEnviar = { throw IOException("respuesta perdida") }
        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())
        manejador.alEnviar = {}

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        // Las dos veces salió la misma fila, con el mismo id de entidad (la clave de idempotencia) y
        // el mismo payload; no se creó ninguna fila nueva.
        assertEquals(2, manejador.enviadas.size)
        assertEquals(setOf(fila.id), manejador.enviadas.map { it.id }.toSet())
        assertEquals(setOf("e-1"), manejador.enviadas.map { it.entidadId }.toSet())
        assertEquals(setOf("""{"id":"e-1"}"""), manejador.enviadas.map { it.payload }.toSet())
        assertTrue(dao.filas().isEmpty())
    }

    // ---- payload cifrado (D-74) ----

    @Test
    fun `el manejador recibe el payload en claro y la fila guardada sigue cifrada`() = runTest(dispatcher) {
        val fila = encolar("e-1", payload = """{"pesoKg":82.5}""")
        manejador.alEnviar = { throw IOException("sin red") }

        procesador.procesar()

        assertEquals("""{"pesoKg":82.5}""", manejador.enviadas.single().payload)
        assertEquals(fila.payload, dao.fila(fila.seq).payload)
    }

    @Test
    fun `un payload que no se puede descifrar pasa a ERROR PAYLOAD_ILEGIBLE sin enviarse y la cola sigue`() =
        runTest(dispatcher) {
            // Cifrada con otra clave: como si el Keystore hubiera perdido la de la cola.
            val ilegible = dao.agregar(cifradorDeColaDePrueba(claveDePrueba()).cifrar(nueva("ilegible")))
            encolar("siguiente")

            val resultado = procesador.procesar()

            assertEquals(ResultadoProceso.Terminado, resultado)
            val guardada = dao.fila(ilegible.seq)
            assertEquals(EstadoOutbox.ERROR, guardada.estado)
            assertEquals(MOTIVO_PAYLOAD_ILEGIBLE, guardada.ultimoError)
            // Ni se intentó enviar ni se reintenta; el payload queda como estaba.
            assertEquals(listOf("siguiente"), manejador.enviadas.map { it.entidadId })
            assertEquals(ilegible.payload, guardada.payload)
            procesador.procesar()
            assertEquals(1, manejador.enviadas.size)
        }

    @Test
    fun `un payload cifrado copiado de otra fila no se envia`() = runTest(dispatcher) {
        val original = cifrador.cifrar(nueva("original"))
        val copiada = dao.agregar(nueva("copiada").copy(payload = original.payload))

        procesador.procesar()

        assertTrue(manejador.enviadas.isEmpty())
        assertEquals(MOTIVO_PAYLOAD_ILEGIBLE, dao.fila(copiada.seq).ultimoError)
    }

    @Test
    fun `una fila sin cifrar no se envia aunque el payload sea JSON valido`() = runTest(dispatcher) {
        val sinCifrar = dao.agregar(nueva("inyectada"))

        procesador.procesar()

        assertTrue(manejador.enviadas.isEmpty())
        assertEquals(EstadoOutbox.ERROR, dao.fila(sinCifrar.seq).estado)
        assertEquals(MOTIVO_PAYLOAD_ILEGIBLE, dao.fila(sinCifrar.seq).ultimoError)
    }

    @Test
    fun `si el Keystore falla de forma pasajera la cola espera sin descartar nada ni sumar intentos`() =
        runTest(dispatcher) {
            val primera = encolar("primera")
            val segunda = encolar("segunda")
            val keystoreRoto = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") })
            val conKeystoreRoto = crearProcesador(dao, manejador, keystoreRoto)

            assertEquals(ResultadoProceso.Reintentar, conKeystoreRoto.procesar())

            assertTrue(manejador.enviadas.isEmpty())
            val guardada = dao.fila(primera.seq)
            assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
            assertEquals(0, guardada.intentos)
            assertEquals(MOTIVO_CLAVE_NO_DISPONIBLE, guardada.ultimoError)
            assertEquals(EstadoOutbox.PENDIENTE, dao.fila(segunda.seq).estado)
            // Cuando el Keystore vuelve, las filas siguen intactas y se envían en orden.
            assertEquals(ResultadoProceso.Terminado, procesador.procesar())
            assertEquals(listOf("primera", "segunda"), manejador.enviadas.map { it.entidadId })
        }

    // ---- tope de reintentos (D-75) ----

    @Test
    fun `una fila con 5xx permanente deja de trabar la cola al llegar al tope`() = runTest(dispatcher) {
        val trabada = encolar("trabada")
        encolar("siguiente")
        manejador.alEnviar = { if (it.entidadId == "trabada") throw errorHttp(500, "ERROR_INTERNO") }
        ahora = creadoEn + ANTIGUEDAD_MINIMA_PARA_AGOTAR

        repeat(MAX_INTENTOS_5XX - 1) { intento ->
            assertEquals("intento ${intento + 1}", ResultadoProceso.Reintentar, procesador.procesar())
        }
        assertEquals(MAX_INTENTOS_5XX - 1, dao.fila(trabada.seq).intentos)
        assertTrue(manejador.enviadas.none { it.entidadId == "siguiente" })

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Terminado, resultado)
        val guardada = dao.fila(trabada.seq)
        assertEquals(EstadoOutbox.ERROR, guardada.estado)
        assertEquals(MOTIVO_REINTENTOS_AGOTADOS, guardada.ultimoError)
        assertEquals(MAX_INTENTOS_5XX, guardada.intentos)
        assertEquals("siguiente", manejador.enviadas.last().entidadId)
        assertEquals(listOf(trabada.seq), dao.filas().map { it.seq })
    }

    @Test
    fun `una fila nueva no agota los reintentos aunque pase el tope de 5xx`() = runTest(dispatcher) {
        val fila = encolar("e-1")
        manejador.alEnviar = { throw errorHttp(503, "ERROR") }
        // Una caída de una hora durante un entrenamiento: cada serie dispara un envío.
        ahora = creadoEn + Duration.ofHours(1)

        repeat(MAX_INTENTOS_5XX + 5) { assertEquals(ResultadoProceso.Reintentar, procesador.procesar()) }

        val guardada = dao.fila(fila.seq)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
        assertEquals(MAX_INTENTOS_5XX + 5, guardada.intentos)

        // Al cumplir la antigüedad, el próximo 5xx la pasa a ERROR.
        ahora = creadoEn + ANTIGUEDAD_MINIMA_PARA_AGOTAR
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals(MOTIVO_REINTENTOS_AGOTADOS, dao.fila(fila.seq).ultimoError)
    }

    @Test
    fun `sin conexion, 408, 429, 401 y 409 de concurrencia no cuentan para el tope`() = runTest(dispatcher) {
        val esperas: List<Pair<String, () -> Exception>> = listOf(
            "sin conexion" to { IOException("sin red") },
            "408" to { errorHttp(408, "ERROR") },
            "429" to { errorHttp(429, "ERROR") },
            "401" to { errorHttp(401, "NO_AUTENTICADO") },
            "409" to { errorHttp(409, "CONFLICTO_CONCURRENCIA") },
        )
        for ((nombre, error) in esperas) {
            val dao = FakeOutboxDao()
            val manejador = ManejadorDePrueba().apply { alEnviar = { throw error() } }
            val procesador = crearProcesador(dao, manejador)
            // Ya en el tope y vieja: si contara, pasaría a ERROR.
            val fila = agregar(nueva("e-1").copy(intentos = MAX_INTENTOS_5XX), dao)
            ahora = creadoEn + ANTIGUEDAD_MINIMA_PARA_AGOTAR

            repeat(3) { assertEquals(nombre, ResultadoProceso.Reintentar, procesador.procesar()) }

            val guardada = dao.fila(fila.seq)
            assertEquals(nombre, EstadoOutbox.PENDIENTE, guardada.estado)
            assertEquals(nombre, MAX_INTENTOS_5XX, guardada.intentos)
        }
    }

    // ---- retención para deshacer (D-77) ----

    /** Fila retenida hasta [elegibleDesde], como la de una serie recién registrada. */
    private fun encolarRetenida(entidadId: String, elegibleDesde: Instant): OutboxEntity =
        agregar(nueva(entidadId).copy(elegibleDesdeMillis = elegibleDesde.toEpochMilli()), dao)

    @Test
    fun `una fila retenida al frente no se envia, frena a las siguientes y devuelve Esperar con su instante`() =
        runTest(dispatcher) {
            val elegibleDesde = creadoEn + VENTANA_DESHACER + MARGEN_DESHACER
            val retenida = encolarRetenida("serie", elegibleDesde)
            val siguiente = encolar("finalizar")
            ahora = creadoEn + Duration.ofSeconds(4)

            val resultado = procesador.procesar()

            assertEquals(ResultadoProceso.Esperar(elegibleDesde), resultado)
            assertTrue(manejador.enviadas.isEmpty())
            // Ninguna fila cambió: ni intentos, ni motivo, ni estado.
            assertEquals(listOf(retenida, siguiente), dao.filas())
        }

    @Test
    fun `una fila retenida se envia en cuanto llega su elegibleDesde`() = runTest(dispatcher) {
        val elegibleDesde = creadoEn + Duration.ofSeconds(11)
        encolarRetenida("serie", elegibleDesde)
        ahora = elegibleDesde

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Terminado, resultado)
        assertEquals(listOf("serie"), manejador.enviadas.map { it.entidadId })
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `al tomar una fila retenida para enviarla ya no se puede deshacer, aunque el reloj retroceda durante el envio`() =
        runTest(dispatcher) {
            val elegibleDesde = creadoEn + Duration.ofSeconds(11)
            encolarRetenida("serie", elegibleDesde)
            ahora = elegibleDesde
            var borradasPorDeshacer = -1
            manejador.alEnviar = { fila ->
                assertEquals(null, dao.fila(fila.seq).elegibleDesdeMillis)
                // El reloj vuelve a poco después del registro: sin la liberación, deshacer volvería a valer.
                borradasPorDeshacer = dao.borrarRetenida(
                    alumnoId = ID_ALUMNO,
                    entidadId = "serie",
                    ahoraMillis = (creadoEn + Duration.ofSeconds(2)).toEpochMilli(),
                    margenMillis = MARGEN_DESHACER.toMillis(),
                    retencionMaximaMillis = RETENCION_MAXIMA.toMillis(),
                )
            }

            procesador.procesar()

            assertEquals(0, borradasPorDeshacer)
            assertEquals(listOf("serie"), manejador.enviadas.map { it.entidadId })
        }

    @Test
    fun `una fila sin elegibleDesde nunca se retiene`() = runTest(dispatcher) {
        val fila = encolar("inicio")
        assertEquals(null, fila.elegibleDesdeMillis)

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())
        assertEquals(listOf("inicio"), manejador.enviadas.map { it.entidadId })
    }

    @Test
    fun `con el reloj retrocedido una fila retenida no traba la cola`() = runTest(dispatcher) {
        encolarRetenida("serie", creadoEn + Duration.ofSeconds(11))
        encolar("finalizar")
        // La hora del teléfono volvió atrás: a la fila le falta más que la retención máxima.
        ahora = creadoEn - RETENCION_MAXIMA

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.Terminado, resultado)
        assertEquals(listOf("serie", "finalizar"), manejador.enviadas.map { it.entidadId })
    }

    @Test
    fun `una serie retenida y la finalizacion detras se envian en orden cuando la serie es elegible`() =
        runTest(dispatcher) {
            val elegibleDesde = creadoEn + Duration.ofSeconds(11)
            encolar("inicio")
            encolarRetenida("serie", elegibleDesde)
            encolar("finalizar")
            ahora = creadoEn + Duration.ofSeconds(2)

            assertEquals(ResultadoProceso.Esperar(elegibleDesde), procesador.procesar())
            // El inicio (sin retención) salió; la finalización, que no está retenida, espera a la serie.
            assertEquals(listOf("inicio"), manejador.enviadas.map { it.entidadId })

            ahora = elegibleDesde
            assertEquals(ResultadoProceso.Terminado, procesador.procesar())

            assertEquals(listOf("inicio", "serie", "finalizar"), manejador.enviadas.map { it.entidadId })
            assertTrue(dao.filas().isEmpty())
        }

    @Test
    fun `esperar varias veces una fila retenida no le suma intentos`() = runTest(dispatcher) {
        val elegibleDesde = creadoEn + Duration.ofSeconds(11)
        val retenida = encolarRetenida("serie", elegibleDesde)

        repeat(MAX_INTENTOS_5XX + 1) { segundo ->
            ahora = creadoEn + Duration.ofMillis(segundo * 100L)
            assertEquals(ResultadoProceso.Esperar(elegibleDesde), procesador.procesar())
        }

        val guardada = dao.fila(retenida.seq)
        assertEquals(0, guardada.intentos)
        assertEquals(null, guardada.ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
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
