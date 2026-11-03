package com.glasser.android.feature.alumnos.data

import app.cash.turbine.test
import com.glasser.android.core.database.DatosLocalesDeUsuarioRoom
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.sync.CifradorDeCola
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.testutil.FakeAlumnoApi
import com.glasser.android.testutil.FakeAlumnoDao
import com.glasser.android.testutil.FakeConsentimientoLocalDao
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
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.ID_OTRO_COACH
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.alumnoDto
import com.glasser.android.testutil.altaAlumnoResponseDto
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.security.ProviderException
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlumnoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeAlumnoApi()
    private val alumnoDao = FakeAlumnoDao()
    private val consentimientoLocalDao = FakeConsentimientoLocalDao()
    private val outboxDao = FakeOutboxDao()
    private val programador = FakeProgramadorSync()
    private val sesion = FakeSesionActual(coachId = ID_COACH)
    private val instanteFijo = Instant.parse("2026-02-20T12:00:00Z")
    private val cifrador = cifradorDeColaDePrueba()

    private fun crearRepositorio(
        transaccion: TransactionRunner = TransaccionDirecta(),
        programador: ProgramadorSync = this.programador,
        consentimientoLocalDao: ConsentimientoLocalDao = this.consentimientoLocalDao,
        outboxDao: OutboxDao = this.outboxDao,
        cifrador: CifradorDeCola = this.cifrador,
    ) = AlumnoRepositoryImpl(
        api = api,
        transaccion = transaccion,
        alumnoDao = alumnoDao,
        consentimientoLocalDao = consentimientoLocalDao,
        cola = ColaDeSalida(outboxDao, cifrador),
        programador = programador,
        sesion = sesion,
        json = Json,
        reloj = { instanteFijo },
        io = dispatcher,
    )

    private val repositorio = crearRepositorio()

    @Test
    fun `altaEInvitacion exitosa devuelve el alumno con la password y lo guarda en Room`() = runTest(dispatcher) {
        api.alAlta = { altaAlumnoResponseDto() }

        val resultado = repositorio.altaEInvitacion("Juan Pérez", "juan@ejemplo.com", null)

        val alta = resultado.getOrNull()
        assertEquals(ID_ALUMNO, alta?.alumno?.id)
        assertEquals("Provisoria123", alta?.passwordProvisoria)
        assertEquals(instanteFijo, alta?.alumno?.creadoEn)
        assertNull(alta?.alumno?.consentimientoEn)
        // Se escribió en Room, con el coachId de la sesión.
        val guardado = alumnoDao.contenido().single()
        assertEquals(ID_ALUMNO, guardado.id)
        assertEquals(ID_COACH, guardado.coachId)
        assertEquals("juan@ejemplo.com", api.altasRecibidas.single().email)
    }

    @Test
    fun `altaEInvitacion con email en uso da EmailEnUso y no toca Room`() = runTest(dispatcher) {
        api.alAlta = { throw errorHttp(409, "EMAIL_EN_USO") }

        val error = repositorio.altaEInvitacion("Juan Pérez", "juan@ejemplo.com", null).exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.EmailEnUso)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `altaEInvitacion sin red da SinConexion`() = runTest(dispatcher) {
        api.alAlta = { throw IOException("sin red") }

        val error = repositorio.altaEInvitacion("Juan", "juan@ejemplo.com", null).exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.SinConexion)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `editar con 404 da NoEncontrado y no toca Room`() = runTest(dispatcher) {
        api.alEditar = { _, _ -> throw errorHttp(404, "NO_ENCONTRADO") }

        val error = repositorio.editar(ID_ALUMNO, "Hernia").exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.NoEncontrado)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `pausar exitoso guarda el alumno actualizado en Room`() = runTest(dispatcher) {
        api.alPausar = { alumnoDto(estado = "PAUSADO") }

        val resultado = repositorio.pausar(ID_ALUMNO)

        assertEquals("PAUSADO", alumnoDao.contenido().single().estado)
        assertTrue(resultado.isSuccess)
    }

    @Test
    fun `sincronizar con lista vacia deja Room vacio`() = runTest(dispatcher) {
        api.alListar = { emptyList() }

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `sincronizar con tres alumnos reemplaza la copia local`() = runTest(dispatcher) {
        // Había uno viejo del mismo coach que ya no está en el backend: se reemplaza por completo.
        alumnoDao.guardar(alumnoDto(id = "viejo").toEntity(ID_COACH))
        api.alListar = {
            listOf(
                alumnoDto(id = "a", nombre = "Ana"),
                alumnoDto(id = "b", nombre = "Beto"),
                alumnoDto(id = "c", nombre = "Carla", consentimientoEn = "2026-01-20T09:00:00Z"),
            )
        }

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        val ids = alumnoDao.contenido().map { it.id }.toSet()
        assertEquals(setOf("a", "b", "c"), ids)
        val carla = alumnoDao.contenido().first { it.id == "c" }
        assertEquals(Instant.parse("2026-01-20T09:00:00Z").toEpochMilli(), carla.consentimientoEnMillis)
    }

    // ---- respuestas que llegan después de cerrar la sesión (D-65) ----

    @Test
    fun `una respuesta que llega despues del logout no se escribe en Room`() = runTest(dispatcher) {
        // Retrofit ya leyó el cuerpo cuando el coach cerró sesión: cancelar las requests no la frena.
        var requests = 0
        fun logoutDuranteLaRequest() {
            requests++
            sesion.establecer(coachId = null)
        }
        api.alListar = { logoutDuranteLaRequest(); listOf(alumnoDto()) }
        api.alAlta = { logoutDuranteLaRequest(); altaAlumnoResponseDto() }
        api.alEditar = { _, _ -> logoutDuranteLaRequest(); alumnoDto(restriccionesSalud = "Hernia") }
        api.alPausar = { logoutDuranteLaRequest(); alumnoDto(estado = "PAUSADO") }
        api.alReactivar = { logoutDuranteLaRequest(); alumnoDto() }
        api.alBaja = { logoutDuranteLaRequest() }
        api.alDetalle = { alumnoDto(estado = "BAJA") }

        val acciones: List<Pair<String, suspend () -> Result<*>>> = listOf(
            "sincronizar" to { repositorio.sincronizar() },
            "altaEInvitacion" to { repositorio.altaEInvitacion("Juan Pérez", "juan@ejemplo.com", "Hernia") },
            "editar" to { repositorio.editar(ID_ALUMNO, "Hernia") },
            "pausar" to { repositorio.pausar(ID_ALUMNO) },
            "reactivar" to { repositorio.reactivar(ID_ALUMNO) },
            "baja" to { repositorio.baja(ID_ALUMNO) },
        )

        for ((nombre, accion) in acciones) {
            sesion.establecer(coachId = ID_COACH)

            val error = accion().exceptionOrNull()

            assertTrue(nombre, error is ErrorDeAlumno.Inesperado)
            assertTrue(nombre, alumnoDao.contenido().isEmpty())
        }
        assertEquals(acciones.size, requests) // todas llegaron a la red antes del logout
    }

    @Test
    fun `si entro otro coach durante la request no se escribe con el coachId anterior`() = runTest(dispatcher) {
        alumnoDao.guardar(alumnoDto(id = "del-otro").toEntity(ID_OTRO_COACH))
        api.alListar = {
            sesion.establecer(coachId = ID_OTRO_COACH)
            emptyList()
        }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.Inesperado)
        // Ni se reemplazó la lista del coach anterior ni se tocó la del que entró.
        assertEquals(listOf("del-otro"), alumnoDao.contenido().map { it.id })
    }

    @Test
    fun `la sesion se verifica dentro de la misma transaccion que escribe`() = runTest(dispatcher) {
        val transaccion = TransaccionRegistrada()
        val fueraDeTransaccion = mutableListOf<String>()
        val sesionQueRegistra = object : SesionActual by sesion {
            override suspend fun coachId(): String? {
                if (transaccion.abiertas == 0) fueraDeTransaccion += "coachId"
                return sesion.coachId()
            }
        }
        val dao = object : AlumnoDao by alumnoDao {
            override suspend fun guardar(alumno: AlumnoEntity) {
                if (transaccion.abiertas == 0) fueraDeTransaccion += "guardar"
                alumnoDao.guardar(alumno)
            }
        }
        val repositorio = AlumnoRepositoryImpl(
            api = api,
            transaccion = transaccion,
            alumnoDao = dao,
            consentimientoLocalDao = consentimientoLocalDao,
            cola = ColaDeSalida(outboxDao, cifrador),
            programador = programador,
            sesion = sesionQueRegistra,
            json = Json,
            reloj = { instanteFijo },
            io = dispatcher,
        )
        api.alPausar = { alumnoDto(estado = "PAUSADO") }

        repositorio.pausar(ID_ALUMNO)

        assertEquals(1, transaccion.cantidad)
        // La única lectura fuera de la transacción es la de antes de la request.
        assertEquals(listOf("coachId"), fueraDeTransaccion)
        assertEquals("PAUSADO", alumnoDao.contenido().single().estado)
    }

    @Test
    fun `alumnos emite los del coach de la sesion desde Room`() = runTest(dispatcher) {
        alumnoDao.guardar(alumnoDto(id = "a", nombre = "Ana").toEntity(ID_COACH))
        alumnoDao.guardar(alumnoDto(id = "x", nombre = "Otro").toEntity("otro-coach"))

        repositorio.alumnos().test {
            val lista = awaitItem()
            assertEquals(listOf("a"), lista.map { it.id })
        }
    }

    @Test
    fun `alumno emite el del coach de la sesion y null si es de otro coach o no hay sesion`() = runTest(dispatcher) {
        alumnoDao.guardar(alumnoDto(id = "a", nombre = "Ana").toEntity(ID_COACH))
        alumnoDao.guardar(alumnoDto(id = "x", nombre = "Otro").toEntity(ID_OTRO_COACH))

        repositorio.alumno("a").test {
            assertEquals("Ana", awaitItem()?.nombre)

            sesion.establecer(coachId = null)
            assertNull(awaitItem())
        }
        sesion.establecer(coachId = ID_COACH)
        repositorio.alumno("x").test {
            assertNull(awaitItem())
        }
    }

    @Test
    fun `aceptarConsentimiento escribe la marca local y la fila de la cola, programa el envio y no llama a la red`() =
        runTest(dispatcher) {
            // El alumno no tiene fila propia en `alumno` (es la copia del coach): la marca no depende de ella.
            sesion.establecer(alumnoId = ID_ALUMNO)

            val resultado = repositorio.aceptarConsentimiento()

            assertTrue(resultado.isSuccess)
            val fila = outboxDao.filas().single()
            assertEquals(ID_ALUMNO, fila.alumnoId)
            assertEquals("CONSENTIMIENTO_ACEPTADO", fila.tipoOperacion)
            assertEquals("ALUMNO", fila.entidad)
            assertEquals(ID_ALUMNO, fila.entidadId)
            // Payload mínimo (solo el cuerpo del request, sin datos del alumno) y cifrado (D-74).
            assertTrue(fila.payload.startsWith(CifradorDeCola.PREFIJO_V1))
            assertFalse(fila.payload.contains("acepto"))
            assertEquals("""{"acepto":true}""", cifrador.descifrar(fila))
            assertEquals(instanteFijo.toEpochMilli(), fila.creadoEnMillis)
            assertEquals(EstadoOutbox.PENDIENTE, fila.estado)
            assertEquals(0, fila.intentos)
            assertNull(fila.ultimoError)
            assertEquals(4, UUID.fromString(fila.id).version())
            assertEquals(
                listOf(ConsentimientoLocalEntity(ID_ALUMNO, instanteFijo.toEpochMilli())),
                consentimientoLocalDao.contenido(),
            )
            assertTrue(alumnoDao.contenido().isEmpty())
            assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas)
            // La red la usa el SyncWorker, no el repositorio.
            assertTrue(api.consentimientosRecibidos.isEmpty())
        }

    @Test
    fun `aceptarConsentimiento escribe la marca local y la cola dentro de una sola transaccion`() =
        runTest(dispatcher) {
            sesion.establecer(alumnoId = ID_ALUMNO)
            val transaccion = TransaccionRegistrada()
            val escriturasFueraDeTransaccion = mutableListOf<String>()
            val marcaLocal = object : ConsentimientoLocalDao by consentimientoLocalDao {
                override suspend fun insertarSiNoExiste(fila: ConsentimientoLocalEntity) {
                    if (transaccion.abiertas == 0) escriturasFueraDeTransaccion += "consentimiento_local"
                    consentimientoLocalDao.insertarSiNoExiste(fila)
                }
            }
            val cola = object : OutboxDao by outboxDao {
                override suspend fun insertar(fila: OutboxEntity) {
                    if (transaccion.abiertas == 0) escriturasFueraDeTransaccion += "outbox"
                    outboxDao.insertar(fila)
                }
            }

            crearRepositorio(transaccion = transaccion, consentimientoLocalDao = marcaLocal, outboxDao = cola)
                .aceptarConsentimiento()

            assertEquals(1, transaccion.cantidad)
            assertEquals(emptyList<String>(), escriturasFueraDeTransaccion)
            assertEquals(1, consentimientoLocalDao.contenido().size)
            assertEquals(1, outboxDao.filas().size)
        }

    @Test
    fun `aceptarConsentimiento de nuevo no pisa la fecha de la primera aceptacion`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)
        consentimientoLocalDao.insertarSiNoExiste(ConsentimientoLocalEntity(ID_ALUMNO, aceptadoEnMillis = 1_000L))

        repositorio.aceptarConsentimiento()

        assertEquals(listOf(ConsentimientoLocalEntity(ID_ALUMNO, 1_000L)), consentimientoLocalDao.contenido())
    }

    @Test
    fun `aceptarConsentimiento programa el envio al terminar la transaccion, nunca dentro`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)
        var dentroDeLaTransaccion = false
        val transaccion = object : TransactionRunner {
            override suspend fun <R> invoke(bloque: suspend () -> R): R {
                dentroDeLaTransaccion = true
                try {
                    return bloque()
                } finally {
                    dentroDeLaTransaccion = false
                }
            }
        }
        val programadoDentro = mutableListOf<Boolean>()
        val programador = object : ProgramadorSync {
            override fun sincronizarAhora() {
                programadoDentro += dentroDeLaTransaccion
            }

            override fun sincronizarEn(espera: Duration) = error("no se usa")

            override fun programar() = error("no se usa")

            override fun cancelar() = error("no se usa")
        }

        crearRepositorio(transaccion, programador).aceptarConsentimiento()

        assertEquals(listOf(false), programadoDentro)
        assertEquals(1, outboxDao.filas().size)
    }

    @Test
    fun `aceptarConsentimiento con el Keystore roto falla con Inesperado y no escribe nada en claro`() =
        runTest(dispatcher) {
            sesion.establecer(alumnoId = ID_ALUMNO)
            val keystoreRoto = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") })

            val resultado = crearRepositorio(cifrador = keystoreRoto).aceptarConsentimiento()

            assertTrue(resultado.exceptionOrNull() is ErrorDeAlumno.Inesperado)
            assertTrue(outboxDao.filas().isEmpty())
            // La cola se escribe primero: la marca local tampoco quedó, ni siquiera sin rollback real.
            assertTrue(consentimientoLocalDao.contenido().isEmpty())
            assertTrue(programador.llamadas.isEmpty())
        }

    @Test
    fun `aceptarConsentimiento sin sesion de alumno falla con Inesperado y no encola nada`() = runTest(dispatcher) {
        val resultado = repositorio.aceptarConsentimiento()

        assertTrue(resultado.exceptionOrNull() is ErrorDeAlumno.Inesperado)
        assertTrue(outboxDao.filas().isEmpty())
        assertTrue(consentimientoLocalDao.contenido().isEmpty())
        assertTrue(programador.llamadas.isEmpty())
    }

    @Test
    fun `consentimientoAceptado emite true en cuanto se acepta, sin esperar a la red`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)

        repositorio.consentimientoAceptado().test {
            assertFalse(awaitItem())

            repositorio.aceptarConsentimiento()

            assertTrue(awaitItem())
        }
        assertTrue(api.consentimientosRecibidos.isEmpty())
    }

    @Test
    fun `consentimientoAceptado emite true al reabrir la app con el consentimiento ya aceptado`() =
        runTest(dispatcher) {
            sesion.establecer(alumnoId = ID_ALUMNO)
            repositorio.aceptarConsentimiento()

            // Un repositorio nuevo sobre la misma base, como al reabrir la app.
            crearRepositorio().consentimientoAceptado().test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `el consentimiento de otro alumno no cuenta`() = runTest(dispatcher) {
        consentimientoLocalDao.insertarSiNoExiste(ConsentimientoLocalEntity(ID_OTRO_ALUMNO, 1_000L))
        sesion.establecer(alumnoId = ID_ALUMNO)

        repositorio.consentimientoAceptado().test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `consentimientoAceptado sin sesion de alumno emite false`() = runTest(dispatcher) {
        consentimientoLocalDao.insertarSiNoExiste(ConsentimientoLocalEntity(ID_ALUMNO, 1_000L))

        repositorio.consentimientoAceptado().test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `consentimientoAceptado sigue a la sesion, tras cerrar y volver a entrar el mismo alumno sigue aceptado`() =
        runTest(dispatcher) {
            sesion.establecer(alumnoId = ID_ALUMNO)
            repositorio.aceptarConsentimiento()

            repositorio.consentimientoAceptado().test {
                assertTrue(awaitItem())

                sesion.establecer(alumnoId = null)
                assertFalse(awaitItem())

                sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
                expectNoEvents()

                sesion.establecer(alumnoId = ID_ALUMNO)
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `el logout no borra la marca local del consentimiento`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)
        repositorio.aceptarConsentimiento()
        val rutinaDao = FakeRutinaDao()

        // La misma limpieza que hacen el logout y el login (D-57), sobre los fakes de este test.
        val entrenamientoDao = FakeEntrenamientoDao(outboxDao)
        DatosLocalesDeUsuarioRoom(
            TransaccionDirecta(), alumnoDao, rutinaDao, entrenamientoDao, FakeDescansoDao(entrenamientoDao),
            FakePlanAlimentacionDao(), FakeRegistroComidaDao(), FakeAlimentoDao(),
            FakeRegistroPesoDao(), FakeFotoProgresoDao(), almacenDeFotosDePrueba(), com.glasser.android.testutil.FakeLimpiadorDeFotosEnCache(),
            com.glasser.android.testutil.FakeRachaDao(), com.glasser.android.testutil.FakeTableroDao(), com.glasser.android.testutil.FakeResumenSemanalDao(), com.glasser.android.testutil.FakeZonasInformadas(),
        ).borrar()

        assertEquals(1, consentimientoLocalDao.contenido().size)
        repositorio.consentimientoAceptado().test {
            assertTrue(awaitItem())
        }
    }
}
