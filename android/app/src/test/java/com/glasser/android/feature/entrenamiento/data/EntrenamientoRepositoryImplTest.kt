package com.glasser.android.feature.entrenamiento.data

import app.cash.turbine.test
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.sync.CifradorDeCola
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity
import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeEjercicioDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.cifradorDeColaDePrueba
import java.security.ProviderException
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntrenamientoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val outboxDao = FakeOutboxDao()
    private val dao = FakeEntrenamientoDao(outboxDao)
    private val rutinaDao = FakeRutinaDao()
    private val ejercicioDao = FakeEjercicioDao()
    private val transaccion = TransaccionRegistrada()
    private val programador = FakeProgramadorSync()
    private val descansoDao = FakeDescansoDao(dao)
    private val alarma = FakeAlarmaDeDescanso()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private val inicio = Instant.parse("2026-10-24T10:00:00.123Z")
    private var ahora = inicio

    /** Programaciones hechas con una transacción abierta: siempre tiene que quedar vacía. */
    private val programadoDentro = mutableListOf<String>()

    private fun crearRepositorio(
        transaccion: TransactionRunner = this.transaccion,
        cifrador: CifradorDeCola = this.cifrador,
    ) = EntrenamientoRepositoryImpl(
        dao = EntrenamientoDaoQueExigeTransaccion(dao, this.transaccion),
        rutinaDao = rutinaDao,
        ejercicioDao = ejercicioDao,
        outboxDao = OutboxDaoQueExigeTransaccion(outboxDao, this.transaccion),
        transaccion = transaccion,
        cola = ColaDeSalida(OutboxDaoQueExigeTransaccion(outboxDao, this.transaccion), cifrador),
        programador = programador,
        descansoDao = descansoDao,
        alarma = alarma,
        sesion = sesion,
        json = json,
        reloj = { ahora },
        io = dispatcher,
    )

    private val repositorio = crearRepositorio()

    @Before
    fun preparar() = runBlocking {
        programador.alLlamar = { if (transaccion.abiertas > 0) programadoDentro += "programado dentro" }
        guardarRutina(ID_ALUMNO, prefijo = "", version = 3)
        guardarRutina(ID_OTRO_ALUMNO, prefijo = "otro-", version = 1)
        // El catálogo guardado en el celular, del que salen los reemplazos y los extras (D-96).
        ejercicioDao.insertarGrupos(listOf(GrupoMuscularEntity("g-pecho", "Pecho"), GrupoMuscularEntity("g-espalda", "Espalda")))
        ejercicioDao.insertarEjercicios(
            listOf(
                EjercicioEntity("ej-press", "Press de banca", "press de banca", "g-pecho"),
                EjercicioEntity("ej-remo", "Remo con barra", "remo con barra", "g-espalda"),
                EjercicioEntity("ej-aperturas", "Aperturas", "aperturas", "g-pecho"),
                EjercicioEntity("ej-dominadas", "Dominadas", "dominadas", "g-espalda"),
            ),
        )
    }

    /** Rutina propia (sin coach, D-58) de dos días; el Día 1 tiene press (pide RIR) y remo. */
    private suspend fun guardarRutina(alumnoId: String, prefijo: String, version: Int) {
        rutinaDao.insertarRutina(RutinaVigenteEntity(alumnoId, coachId = null, version = version, fechaInicioMillis = 0))
        rutinaDao.insertarDias(
            listOf(
                DiaRutinaVigenteEntity("${prefijo}dia-1", alumnoId, orden = 0, nombre = "Pecho"),
                DiaRutinaVigenteEntity("${prefijo}dia-2", alumnoId, orden = 1, nombre = ""),
            ),
        )
        rutinaDao.insertarEjercicios(
            listOf(
                // Se insertan fuera de orden: la copia tiene que quedar en el orden de la rutina.
                ejercicio("${prefijo}er-remo", "${prefijo}dia-1", alumnoId, orden = 1, ejercicioId = "ej-remo", pideRir = false),
                ejercicio("${prefijo}er-press", "${prefijo}dia-1", alumnoId, orden = 0, ejercicioId = "ej-press", pideRir = true),
                ejercicio("${prefijo}er-sentadilla", "${prefijo}dia-2", alumnoId, orden = 0, ejercicioId = "ej-sentadilla", pideRir = false),
            ),
        )
    }

    private fun ejercicio(id: String, diaId: String, alumnoId: String, orden: Int, ejercicioId: String, pideRir: Boolean) =
        EjercicioRutinaVigenteEntity(
            id = id, diaId = diaId, alumnoId = alumnoId, orden = orden, ejercicioId = ejercicioId, nombre = "Ejercicio $ejercicioId",
            grupoMuscular = "Pecho", series = 4, repeticionesMin = 8, repeticionesMax = 12, descansoSegundos = 90,
            cargaSugeridaKg = 60.5, pideRir = pideRir, nota = null,
        )

    private fun nueva(ejercicio: String = "er-press", peso: Int = 6_250, reps: Int = 10, rir: Int? = 2) =
        NuevaSerie(ejercicio, peso, reps, rir)

    private suspend fun iniciar(dia: String = "dia-1"): String = repositorio.iniciar(dia).getOrThrow()

    private fun filaDe(entidadId: String): OutboxEntity = outboxDao.filas().single { it.entidadId == entidadId }

    private fun payloadDe(entidadId: String): String = requireNotNull(cifrador.descifrar(filaDe(entidadId)))

    private fun sinCambios() {
        assertTrue(dao.entrenamientos().isEmpty())
        assertTrue(dao.series().isEmpty())
        assertTrue(outboxDao.filas().isEmpty())
        assertTrue(programador.llamadas.isEmpty())
    }

    // ---- iniciar ----

    @Test
    fun `iniciar guarda la sesion con la copia del dia y su version y encola el inicio en la misma transaccion`() =
        runTest(dispatcher) {
            val id = iniciar()

            val sesionGuardada = dao.entrenamientos().single()
            assertEquals(id, sesionGuardada.id)
            assertEquals(ID_ALUMNO, sesionGuardada.alumnoId)
            assertEquals("dia-1", sesionGuardada.diaRutinaId)
            assertEquals(3, sesionGuardada.versionRutina)
            assertEquals(0, sesionGuardada.diaOrden)
            assertEquals("Pecho", sesionGuardada.diaNombre)
            assertEquals(listOf("er-press", "er-remo"), sesionGuardada.copiaDia.ejercicios.map { it.id })
            assertEquals(listOf("ej-press", "ej-remo"), sesionGuardada.copiaDia.ejercicios.map { it.ejercicioId })
            assertEquals(EstadoEntrenamiento.EN_CURSO, sesionGuardada.estado)
            assertEquals(inicio.toEpochMilli(), sesionGuardada.iniciadoEnMillis)

            val fila = filaDe(id)
            assertEquals(OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_INICIADO, fila.tipoOperacion)
            assertEquals(OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO, fila.entidad)
            assertEquals(ID_ALUMNO, fila.alumnoId)
            assertNull(fila.elegibleDesdeMillis)
            assertEquals(
                IniciarEntrenamientoRequestDto(id, "dia-1", "2026-10-24T10:00:00.123Z"),
                json.decodeFromString<IniciarEntrenamientoRequestDto>(payloadDe(id)),
            )
            // Payload cifrado en la base (D-74).
            assertTrue(fila.payload.startsWith(CifradorDeCola.PREFIJO_V1))
            assertEquals(1, transaccion.cantidad)
            assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas)
            assertTrue(programadoDentro.isEmpty())
        }

    @Test
    fun `el id de la sesion y el de la serie son UUID v4 generados en el dispositivo`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()

        assertEquals(4, UUID.fromString(sesionId).version())
        assertEquals(4, UUID.fromString(serieId).version())
    }

    @Test
    fun `iniciar con un dia que no es de la rutina del alumno falla y no escribe nada`() = runTest(dispatcher) {
        for (dia in listOf("otro-dia-1", "no-existe")) {
            val resultado = repositorio.iniciar(dia)

            assertTrue(dia, resultado.exceptionOrNull() is ErrorDeEntrenamiento.DiaNoEncontrado)
        }
        sinCambios()
    }

    @Test
    fun `solo puede haber una sesion en curso por alumno`() = runTest(dispatcher) {
        iniciar()

        val resultado = repositorio.iniciar("dia-2")

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.YaHayUnEntrenamientoEnCurso)
        assertEquals(1, dao.entrenamientos().size)
        assertEquals(1, outboxDao.filas().size)
        assertEquals(1, programador.llamadas.size)
    }

    @Test
    fun `la sesion en curso de otro alumno no impide empezar`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        repositorio.iniciar("otro-dia-1").getOrThrow()
        sesion.establecer(alumnoId = ID_ALUMNO)

        assertTrue(repositorio.iniciar("dia-1").isSuccess)
    }

    @Test
    fun `con el Keystore roto ninguna escritura guarda nada ni programa el envio`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val antes = Triple(dao.entrenamientos(), dao.series(), outboxDao.filas())
        val llamadasAntes = programador.llamadas.toList()
        val conKeystoreRoto = crearRepositorio(cifrador = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        assertTrue(conKeystoreRoto.registrarSerie(sesionId, nueva()).exceptionOrNull() is ErrorDeEntrenamiento.NoSePudoGuardar)
        assertTrue(conKeystoreRoto.finalizar(sesionId).exceptionOrNull() is ErrorDeEntrenamiento.NoSePudoGuardar)

        assertEquals(antes, Triple(dao.entrenamientos(), dao.series(), outboxDao.filas()))
        assertEquals(llamadasAntes, programador.llamadas.toList())
        assertEquals(serieId, dao.series().single().id)
    }

    @Test
    fun `iniciar con el Keystore roto no deja la sesion ni la fila`() = runTest(dispatcher) {
        val conKeystoreRoto = crearRepositorio(cifrador = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        val resultado = conKeystoreRoto.iniciar("dia-1")

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.NoSePudoGuardar)
        sinCambios()
    }

    @Test
    fun `sin sesion de alumno no escribe nada`() = runTest(dispatcher) {
        sesion.establecer(coachId = "coach-1", alumnoId = null)

        assertTrue(repositorio.iniciar("dia-1").exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
        assertTrue(repositorio.registrarSerie("e-1", nueva()).exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
        assertTrue(repositorio.deshacerSerie("s-1").exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
        assertTrue(repositorio.finalizar("e-1").exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
        sinCambios()
    }

    @Test
    fun `si la sesion cambia antes de la transaccion (logout) no escribe nada del alumno anterior`() =
        runTest(dispatcher) {
            // El logout borra la sesión entre que el repositorio la leyó y la transacción.
            val conLogoutEnElMedio = object : TransactionRunner {
                override suspend fun <R> invoke(bloque: suspend () -> R): R {
                    sesion.establecer(alumnoId = null)
                    return transaccion(bloque)
                }
            }

            val resultado = crearRepositorio(transaccion = conLogoutEnElMedio).iniciar("dia-1")

            assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
            sinCambios()
        }

    // ---- registrar una serie ----

    @Test
    fun `registrar una serie la guarda con el ejercicio de la copia y la encola retenida para deshacer`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            ahora = inicio.plusSeconds(60)

            val serieId = repositorio.registrarSerie(sesionId, nueva(peso = 6_250, reps = 9, rir = 1)).getOrThrow()

            val serie = dao.series().single()
            assertEquals(serieId, serie.id)
            assertEquals(sesionId, serie.entrenamientoId)
            assertEquals(ID_ALUMNO, serie.alumnoId)
            assertEquals("ej-press", serie.ejercicioId)
            assertEquals("er-press", serie.ejercicioRutinaId)
            assertEquals(1, serie.orden)
            assertEquals(ahora.toEpochMilli(), serie.realizadaEnMillis)

            val fila = filaDe(serieId)
            assertEquals(OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA, fila.tipoOperacion)
            assertEquals(OperacionDeEntrenamiento.ENTIDAD_SERIE, fila.entidad)
            assertEquals(ahora.toEpochMilli(), fila.creadoEnMillis)
            assertEquals(ahora.plusSeconds(11).toEpochMilli(), fila.elegibleDesdeMillis)
            assertEquals(
                SerieRegistradaPayload(
                    entrenamientoId = sesionId,
                    serie = RegistrarSerieRequestDto(serieId, "ej-press", "er-press", 1, 6_250, 9, 1, ahora.toString()),
                ),
                json.decodeFromString<SerieRegistradaPayload>(payloadDe(serieId)),
            )
            assertTrue(payloadDe(serieId).contains("\"pesoKg\":62.50"))
            assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA, FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas)
            assertTrue(programadoDentro.isEmpty())
            // La fila del inicio quedó adelante: la serie nunca sale antes que su sesión.
            assertEquals(listOf(sesionId, serieId), outboxDao.filas().sortedBy { it.seq }.map { it.entidadId })
        }

    @Test
    fun `el RIR no es obligatorio aunque el ejercicio lo pida`() = runTest(dispatcher) {
        val sesionId = iniciar()

        val resultado = repositorio.registrarSerie(sesionId, nueva(ejercicio = "er-press", rir = null))

        assertTrue(resultado.isSuccess)
        assertNull(dao.series().single().rir)
    }

    @Test
    fun `el orden es el siguiente al ultimo, tambien despues de deshacer`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        repositorio.registrarSerie(sesionId, nueva(ejercicio = "er-remo")).getOrThrow()
        val tercera = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        assertEquals(listOf(1, 2, 3), dao.series().map { it.orden })

        repositorio.deshacerSerie(tercera).getOrThrow()
        repositorio.registrarSerie(sesionId, nueva()).getOrThrow()

        assertEquals(listOf(1, 2, 3), dao.series().map { it.orden }.sorted())
    }

    @Test
    fun `valida los rangos sin escribir nada`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val estadoAntes = Triple(dao.entrenamientos(), dao.series(), outboxDao.filas())
        val casos = listOf(
            nueva(peso = -1) to ErrorDeEntrenamiento.PesoFueraDeRango::class,
            nueva(peso = 100_000) to ErrorDeEntrenamiento.PesoFueraDeRango::class,
            nueva(reps = 0) to ErrorDeEntrenamiento.RepeticionesFueraDeRango::class,
            nueva(reps = 101) to ErrorDeEntrenamiento.RepeticionesFueraDeRango::class,
            nueva(rir = 6) to ErrorDeEntrenamiento.RirFueraDeRango::class,
            nueva(rir = -1) to ErrorDeEntrenamiento.RirFueraDeRango::class,
            nueva(ejercicio = "er-sentadilla") to ErrorDeEntrenamiento.EjercicioFueraDeLaSesion::class,
        )
        for ((serie, error) in casos) {
            val resultado = repositorio.registrarSerie(sesionId, serie)

            assertEquals("$serie", error, resultado.exceptionOrNull()!!::class)
        }
        assertEquals(estadoAntes, Triple(dao.entrenamientos(), dao.series(), outboxDao.filas()))
        assertEquals(1, programador.llamadas.size)
    }

    @Test
    fun `los bordes de los rangos se guardan`() = runTest(dispatcher) {
        val sesionId = iniciar()

        for (serie in listOf(nueva(peso = 0, reps = 1, rir = 0), nueva(peso = 99_999, reps = 100, rir = 5))) {
            assertTrue("$serie", repositorio.registrarSerie(sesionId, serie).isSuccess)
        }
        assertEquals(listOf(0, 99_999), dao.series().map { it.pesoCentesimasKg })
    }

    @Test
    fun `una sesion admite como maximo 200 series`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repeat(200) { assertTrue(repositorio.registrarSerie(sesionId, nueva()).isSuccess) }

        val resultado = repositorio.registrarSerie(sesionId, nueva())

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.LimiteDeSeries)
        assertEquals(200, dao.series().size)
        assertEquals(200, dao.series().maxOf { it.orden })
    }

    @Test
    fun `no se registran series en una sesion finalizada, inexistente o de otro alumno`() = runTest(dispatcher) {
        val propia = iniciar()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        val ajena = repositorio.iniciar("otro-dia-1").getOrThrow()
        sesion.establecer(alumnoId = ID_ALUMNO)
        repositorio.finalizar(propia).getOrThrow()
        val seriesAntes = dao.series()

        assertTrue(repositorio.registrarSerie(propia, nueva()).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoFinalizado)
        assertTrue(repositorio.registrarSerie(ajena, nueva()).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoNoEncontrado)
        assertTrue(repositorio.registrarSerie("no-existe", nueva()).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoNoEncontrado)
        assertEquals(seriesAntes, dao.series())
    }

    // ---- deshacer ----

    @Test
    fun `deshacer dentro de la ventana borra la serie y su fila en una transaccion`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val transaccionesAntes = transaccion.cantidad
        val llamadasAntes = programador.llamadas.size
        // Último milisegundo de la ventana: faltan más que el margen para que sea elegible.
        ahora = inicio.plusSeconds(10).minusMillis(1)

        val resultado = repositorio.deshacerSerie(serieId)

        assertTrue(resultado.isSuccess)
        assertTrue(dao.series().isEmpty())
        assertEquals(listOf(sesionId), outboxDao.filas().map { it.entidadId })
        assertEquals(transaccionesAntes + 1, transaccion.cantidad)
        // Deshacer no encola nada: no hace falta programar el envío.
        assertEquals(llamadasAntes, programador.llamadas.size)
    }

    @Test
    fun `fuera de la ventana no se puede deshacer y no se borra nada`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val filasAntes = outboxDao.filas()

        for (momento in listOf(inicio.plusSeconds(10), inicio.plusSeconds(11), inicio.plusSeconds(60))) {
            ahora = momento

            assertTrue("$momento", repositorio.deshacerSerie(serieId).exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)
        }
        assertEquals(serieId, dao.series().single().id)
        assertEquals(filasAntes, outboxDao.filas())
    }

    @Test
    fun `una serie ya enviada o rechazada no se puede deshacer`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val enviada = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val rechazada = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        // La cola envió la primera (se borró su fila) y el backend rechazó la segunda.
        outboxDao.borrar(filaDe(enviada).seq)
        outboxDao.marcarError(filaDe(rechazada).seq, "HTTP 409 ORDEN_REPETIDO")

        assertTrue(repositorio.deshacerSerie(enviada).exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)
        assertTrue(repositorio.deshacerSerie(rechazada).exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)

        assertEquals(setOf(enviada, rechazada), dao.series().map { it.id }.toSet())
        assertEquals(EstadoOutbox.ERROR, filaDe(rechazada).estado)
    }

    @Test
    fun `no se puede deshacer una serie de otro alumno`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)

        val resultado = repositorio.deshacerSerie(serieId)

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)
        assertEquals(serieId, dao.series().single().id)
        assertEquals(serieId, filaDe(serieId).entidadId)
    }

    @Test
    fun `despues de finalizar no se puede deshacer aunque la fila siga retenida`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        ahora = inicio.plusSeconds(3)
        repositorio.finalizar(sesionId).getOrThrow()

        val resultado = repositorio.deshacerSerie(serieId)

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)
        assertEquals(serieId, dao.series().single().id)
        assertEquals(serieId, filaDe(serieId).entidadId)
    }

    // ---- finalizar ----

    @Test
    fun `finalizar una sesion activa la cierra ahora y encola el cierre en la misma transaccion`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            ahora = inicio.plus(Duration.ofMinutes(10))
            repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
            ahora = inicio.plus(Duration.ofMinutes(55))
            val transaccionesAntes = transaccion.cantidad

            assertTrue(repositorio.finalizar(sesionId).isSuccess)

            val guardada = dao.entrenamientos().single()
            assertEquals(EstadoEntrenamiento.FINALIZADO, guardada.estado)
            assertEquals(ahora.toEpochMilli(), guardada.finalizadoEnMillis)
            val fila = outboxDao.filas().last()
            assertEquals(OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_FINALIZADO, fila.tipoOperacion)
            assertEquals(OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO, fila.entidad)
            assertEquals(sesionId, fila.entidadId)
            assertNull(fila.elegibleDesdeMillis)
            assertEquals(
                FinalizarEntrenamientoRequestDto(ahora.toString()),
                json.decodeFromString<FinalizarEntrenamientoRequestDto>(requireNotNull(cifrador.descifrar(fila))),
            )
            assertEquals(transaccionesAntes + 1, transaccion.cantidad)
            assertEquals(3, programador.llamadas.size)
            assertTrue(programadoDentro.isEmpty())
        }

    @Test
    fun `una sesion abandonada se cierra en la hora de su ultima serie`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val ultimaSerie = inicio.plus(Duration.ofMinutes(40))
        ahora = ultimaSerie
        repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        ahora = ultimaSerie.plus(Duration.ofHours(3)).plusMillis(1)

        repositorio.finalizar(sesionId).getOrThrow()

        assertEquals(ultimaSerie.toEpochMilli(), dao.entrenamientos().single().finalizadoEnMillis)
        val fila = outboxDao.filas().last()
        assertEquals(
            ultimaSerie.toString(),
            json.decodeFromString<FinalizarEntrenamientoRequestDto>(requireNotNull(cifrador.descifrar(fila))).finalizadoEn,
        )
    }

    @Test
    fun `una sesion con menos de 3 horas sin series se cierra ahora`() = runTest(dispatcher) {
        val sesionId = iniciar()
        ahora = inicio.plus(Duration.ofHours(3))

        repositorio.finalizar(sesionId).getOrThrow()

        assertEquals(ahora.toEpochMilli(), dao.entrenamientos().single().finalizadoEnMillis)
    }

    @Test
    fun `una sesion abandonada sin series se cierra en su inicio`() = runTest(dispatcher) {
        val sesionId = iniciar()
        ahora = inicio.plus(Duration.ofDays(1))

        repositorio.finalizar(sesionId).getOrThrow()

        assertEquals(inicio.toEpochMilli(), dao.entrenamientos().single().finalizadoEnMillis)
    }

    @Test
    fun `finalizar dos veces no encola otra fila ni cambia el cierre`() = runTest(dispatcher) {
        val sesionId = iniciar()
        ahora = inicio.plusSeconds(600)
        repositorio.finalizar(sesionId).getOrThrow()
        val filasAntes = outboxDao.filas()
        val llamadasAntes = programador.llamadas.toList()
        ahora = inicio.plusSeconds(900)

        val resultado = repositorio.finalizar(sesionId)

        assertTrue(resultado.isSuccess)
        assertEquals(filasAntes, outboxDao.filas())
        assertEquals(llamadasAntes, programador.llamadas.toList())
        assertEquals(inicio.plusSeconds(600).toEpochMilli(), dao.entrenamientos().single().finalizadoEnMillis)
    }

    @Test
    fun `no se finaliza una sesion de otro alumno ni una inexistente`() = runTest(dispatcher) {
        val propia = iniciar()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)

        assertTrue(repositorio.finalizar(propia).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoNoEncontrado)
        assertTrue(repositorio.finalizar("no-existe").exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoNoEncontrado)
        assertEquals(EstadoEntrenamiento.EN_CURSO, dao.entrenamientos().single().estado)
    }

    // ---- lecturas ----

    @Test
    fun `la sesion en curso es solo la del alumno de la sesion y cambia con ella`() = runTest(dispatcher) {
        repositorio.observarEnCurso().test {
            assertNull(awaitItem())

            val propia = iniciar()
            val enCurso = awaitItem()
            assertEquals(propia, enCurso?.id)
            assertEquals(listOf("er-press", "er-remo"), enCurso?.ejercicios?.map { it.id })
            assertEquals(3, enCurso?.versionRutina)

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertNull(awaitItem())

            sesion.establecer(alumnoId = ID_ALUMNO)
            assertEquals(propia, awaitItem()?.id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `una sesion se sigue viendo despues de finalizarla`() = runTest(dispatcher) {
        val sesionId = iniciar()

        repositorio.observarSesion(sesionId).test {
            val enCurso = awaitItem()
            assertEquals(sesionId, enCurso?.id)
            assertNull(enCurso?.finalizadoEn)

            ahora = inicio.plusSeconds(600)
            repositorio.finalizar(sesionId).getOrThrow()
            val finalizada = awaitItem()
            assertEquals(sesionId, finalizada?.id)
            assertEquals(ahora, finalizada?.finalizadoEn)
            assertEquals(listOf("er-press", "er-remo"), finalizada?.ejercicios?.map { it.id })
            assertEquals(3, finalizada?.versionRutina)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `la sesion de otro alumno o inexistente no se ve`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repositorio.finalizar(sesionId).getOrThrow()

        repositorio.observarSesion(sesionId).test {
            assertEquals(sesionId, awaitItem()?.id)

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertNull(awaitItem())

            sesion.establecer(alumnoId = ID_ALUMNO)
            assertEquals(sesionId, awaitItem()?.id)
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(repositorio.observarSesion("no-existe").first())
    }

    @Test
    fun `sin sesion de alumno no se ve ninguna sesion`() = runTest(dispatcher) {
        val sesionId = iniciar()
        sesion.establecer(coachId = "coach-1", alumnoId = null)

        assertNull(repositorio.observarSesion(sesionId).first())
    }

    @Test
    fun `las series traen su estado de envio`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val enviada = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val pendiente = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        val rechazada = repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        outboxDao.borrar(filaDe(enviada).seq)
        outboxDao.marcarError(filaDe(rechazada).seq, "HTTP 409 ORDEN_REPETIDO")

        val series = repositorio.observarSeries(sesionId).first()

        assertEquals(listOf(enviada, pendiente, rechazada), series.map { it.id })
        assertEquals(
            listOf(EstadoEnvioSerie.ENVIADA, EstadoEnvioSerie.PENDIENTE, EstadoEnvioSerie.RECHAZADA),
            series.map { it.envio },
        )
        assertEquals(6_250, series.first().pesoCentesimasKg)
    }

    @Test
    fun `las series de una sesion de otro alumno no se ven`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)

        assertTrue(repositorio.observarSeries(sesionId).first().isEmpty())
    }

    @Test
    fun `el estado de envio cuenta series aparte de iniciar y finalizar`() = runTest(dispatcher) {
        repositorio.observarEstadoDeEnvio().test {
            assertEquals(EstadoDeEnvio(0, false, 0), awaitItem())

            val sesionId = iniciar()
            assertEquals(EstadoDeEnvio(0, true, 0), awaitItem())

            repositorio.registrarSerie(sesionId, nueva()).getOrThrow()
            assertEquals(EstadoDeEnvio(1, true, 0), awaitItem())

            outboxDao.borrar(filaDe(sesionId).seq)
            assertEquals(EstadoDeEnvio(1, false, 0), awaitItem())

            val serie = outboxDao.filas().single()
            outboxDao.marcarError(serie.seq, "HTTP 400 VALIDACION")
            assertEquals(EstadoDeEnvio(0, false, 1), awaitItem())

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertEquals(EstadoDeEnvio(0, false, 0), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el dia sugerido es el Dia 1 sin historial y el siguiente al ultimo finalizado`() = runTest(dispatcher) {
        repositorio.observarDiaSugerido().test {
            assertEquals("dia-1", awaitItem()?.id)

            val sesionId = iniciar("dia-1")
            repositorio.finalizar(sesionId).getOrThrow()
            assertEquals("dia-2", awaitItem()?.id)

            ahora = inicio.plus(Duration.ofDays(1))
            val segunda = iniciar("dia-2")
            repositorio.finalizar(segunda).getOrThrow()
            assertEquals("dia-1", awaitItem()?.id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin rutina no hay dia sugerido`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = "alumno-sin-rutina")

        assertNull(repositorio.observarDiaSugerido().first())
    }

    @Test
    fun `la ultima vez sale de la ultima sesion finalizada del alumno que incluye el ejercicio`() =
        runTest(dispatcher) {
            val primera = iniciar()
            repositorio.registrarSerie(primera, nueva(peso = 5_000)).getOrThrow()
            repositorio.registrarSerie(primera, nueva(ejercicio = "er-remo", peso = 4_000)).getOrThrow()
            repositorio.finalizar(primera).getOrThrow()
            ahora = inicio.plus(Duration.ofDays(2))
            val segunda = iniciar()
            repositorio.registrarSerie(segunda, nueva(peso = 6_000, reps = 8)).getOrThrow()
            repositorio.registrarSerie(segunda, nueva(peso = 6_250, reps = 7)).getOrThrow()
            repositorio.finalizar(segunda).getOrThrow()
            // La sesión en curso no cuenta.
            ahora = inicio.plus(Duration.ofDays(3))
            val enCurso = iniciar()
            repositorio.registrarSerie(enCurso, nueva(peso = 9_000)).getOrThrow()

            val ultimaVez = repositorio.observarUltimaVez(listOf("ej-press", "ej-remo", "ej-sentadilla")).first()

            assertEquals(setOf("ej-press", "ej-remo"), ultimaVez.keys)
            assertEquals(listOf(6_000, 6_250), ultimaVez.getValue("ej-press").series.map { it.pesoCentesimasKg })
            assertEquals(8, ultimaVez.getValue("ej-press").primera.repeticiones)
            assertEquals(4_000, ultimaVez.getValue("ej-remo").primera.pesoCentesimasKg)

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertTrue(repositorio.observarUltimaVez(listOf("ej-press")).first().isEmpty())
        }

    // ---- corte del descanso (D-83) ----

    /** Un descanso en curso de la sesión [entrenamientoId], abierto por la serie [serieId]. */
    private suspend fun descansoEnCurso(entrenamientoId: String, serieId: String) {
        descansoDao.guardar(
            DescansoEntity(entrenamientoId, ID_ALUMNO, serieId, finEnMillis = ahora.toEpochMilli() + 90_000, totalSegundos = 90, avisado = false),
        )
    }

    /** Llamadas a la alarma hechas con una transacción abierta: siempre tiene que quedar vacía. */
    private fun alarmaFueraDeLaTransaccion(): MutableList<String> {
        val dentro = mutableListOf<String>()
        alarma.alLlamar = { if (transaccion.abiertas > 0) dentro += "alarma dentro" }
        return dentro
    }

    @Test
    fun `registrar la serie siguiente corta el descanso anterior y cancela su aviso al terminar la transaccion`() =
        runTest(dispatcher) {
            val dentro = alarmaFueraDeLaTransaccion()
            val id = iniciar()
            val primera = repositorio.registrarSerie(id, nueva()).getOrThrow()
            descansoEnCurso(id, primera)

            repositorio.registrarSerie(id, nueva()).getOrThrow()

            assertTrue(descansoDao.filas().isEmpty())
            assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
            assertTrue(dentro.isEmpty())
        }

    @Test
    fun `registrar una serie sin descanso en curso no toca la alarma`() = runTest(dispatcher) {
        val id = iniciar()

        repositorio.registrarSerie(id, nueva()).getOrThrow()

        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `deshacer la serie que abrio el descanso lo corta y cancela su aviso`() = runTest(dispatcher) {
        val id = iniciar()
        val serie = repositorio.registrarSerie(id, nueva()).getOrThrow()
        descansoEnCurso(id, serie)

        repositorio.deshacerSerie(serie).getOrThrow()

        assertTrue(descansoDao.filas().isEmpty())
        assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
    }

    @Test
    fun `si no se puede deshacer la serie el descanso sigue`() = runTest(dispatcher) {
        val id = iniciar()
        val serie = repositorio.registrarSerie(id, nueva()).getOrThrow()
        descansoEnCurso(id, serie)
        ahora = ahora.plusSeconds(30)

        assertTrue(repositorio.deshacerSerie(serie).exceptionOrNull() is ErrorDeEntrenamiento.NoSePuedeDeshacer)

        assertEquals(1, descansoDao.filas().size)
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `finalizar corta el descanso y cancela su aviso al terminar la transaccion`() = runTest(dispatcher) {
        val dentro = alarmaFueraDeLaTransaccion()
        val id = iniciar()
        val serie = repositorio.registrarSerie(id, nueva()).getOrThrow()
        descansoEnCurso(id, serie)

        repositorio.finalizar(id).getOrThrow()

        assertTrue(descansoDao.filas().isEmpty())
        assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
        assertTrue(dentro.isEmpty())
    }

    // ---- reemplazar y agregar ejercicios (D-37, D-96) ----

    @Test
    fun `reemplazar guarda el cambio en Room sin cola ni red, con el id del planificado y su objetivo`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            val rutinaAntes = rutinaDao.propia(ID_ALUMNO)
            val filasAntes = outboxDao.filas()
            val llamadasAntes = programador.llamadas.toList()

            repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-aperturas").getOrThrow()

            val fila = dao.ejerciciosDeSesion().single()
            assertEquals(sesionId, fila.entrenamientoId)
            assertEquals(ID_ALUMNO, fila.alumnoId)
            assertEquals("ej-aperturas", fila.ejercicioId)
            assertEquals("Aperturas", fila.nombre)
            assertEquals("Pecho", fila.grupoMuscular)
            assertEquals("er-press", fila.ejercicioRutinaId)
            assertEquals(4, fila.seriesObjetivo)
            assertEquals(90, fila.descansoSegundos)
            // Nada para enviar ni programar, y la rutina guardada y la copia del día no cambian.
            assertEquals(filasAntes, outboxDao.filas())
            assertEquals(llamadasAntes, programador.llamadas)
            assertEquals(rutinaAntes, rutinaDao.propia(ID_ALUMNO))
            assertEquals(listOf("ej-press", "ej-remo"), dao.entrenamientos().single().copiaDia.ejercicios.map { it.ejercicioId })

            val ejercicios = repositorio.observarSesion(sesionId).first()!!.ejercicios
            assertEquals(listOf("er-press", "er-remo"), ejercicios.map { it.id })
            assertEquals(OrigenDeEjercicio.REEMPLAZO, ejercicios[0].origen)
            assertEquals("ej-aperturas", ejercicios[0].ejercicioId)
            assertEquals("Ejercicio ej-press", ejercicios[0].reemplazaA)
        }

    @Test
    fun `la serie de un reemplazo se encola con el ejercicio que se hizo y el planificado que ocupa`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-aperturas").getOrThrow()

            val serieId = repositorio.registrarSerie(sesionId, nueva(ejercicio = "er-press")).getOrThrow()

            val serie = dao.series().single()
            assertEquals("ej-aperturas", serie.ejercicioId)
            assertEquals("er-press", serie.ejercicioRutinaId)
            val payload = json.decodeFromString<SerieRegistradaPayload>(payloadDe(serieId))
            assertEquals("ej-aperturas", payload.serie.ejercicioId)
            assertEquals("er-press", payload.serie.ejercicioRutinaId)
            assertEquals(serieId, payload.serie.id)
        }

    /** Suma el extra [ejercicioId] con su primera serie (D-100) y devuelve su id en la sesión. */
    private suspend fun sumarExtra(sesionId: String, ejercicioId: String): String {
        repositorio.registrarSerieDeExtraNuevo(sesionId, ejercicioId, pesoCentesimasKg = 4_000, repeticiones = 12, rir = null)
            .getOrThrow()
        return dao.ejerciciosDeSesion().single { it.ejercicioId == ejercicioId && it.ejercicioRutinaId == null }.id
    }

    @Test
    fun `sumar un extra lo guarda despues de los del dia, sin objetivo, con su primera serie en una sola transaccion`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            val transaccionesAntes = transaccion.cantidad
            val llamadasAntes = programador.llamadas.size

            val primeraSerie = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).getOrThrow()
            val segundaSerie = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-aperturas", 2_000, 10, null).getOrThrow()

            assertEquals(transaccionesAntes + 2, transaccion.cantidad)
            val filas = dao.ejerciciosDeSesion()
            assertEquals(listOf(2, 3), filas.map { it.orden })
            assertTrue(filas.all { it.ejercicioRutinaId == null && it.seriesObjetivo == null && it.descansoSegundos == 90 })
            assertTrue(filas.all { UUID.fromString(it.id).version() == 4 })
            assertEquals(4, UUID.fromString(primeraSerie).version())
            val serie = dao.series().single { it.id == primeraSerie }
            assertEquals("ej-dominadas", serie.ejercicioId)
            assertNull(serie.ejercicioRutinaId)
            assertEquals(4_000, serie.pesoCentesimasKg)
            // A la cola van solo las series, retenidas para deshacer; el extra vive en el celular.
            assertEquals(
                setOf(primeraSerie, segundaSerie),
                outboxDao.filas().filter { it.tipoOperacion == OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA }.map { it.entidadId }.toSet(),
            )
            assertTrue(outboxDao.filas().none { fila -> filas.any { it.id == fila.entidadId } })
            assertTrue(filaDe(primeraSerie).elegibleDesdeMillis != null)
            assertEquals(llamadasAntes + 2, programador.llamadas.size)
            assertTrue(programadoDentro.isEmpty())

            val ejercicios = repositorio.observarSesion(sesionId).first()!!.ejercicios
            assertEquals(listOf("er-press", "er-remo") + filas.map { it.id }, ejercicios.map { it.id })
            val extra = ejercicios[2]
            assertEquals(OrigenDeEjercicio.EXTRA, extra.origen)
            assertEquals("Dominadas", extra.nombre)
            assertEquals("Espalda", extra.grupoMuscular)
            assertNull(extra.objetivo)
            assertNull(extra.cargaSugeridaKg)
            assertTrue(extra.incluye(repositorio.observarSeries(sesionId).first().single { it.id == primeraSerie }))
        }

    @Test
    fun `la serie de un extra se encola con su ejercicio y sin planificado, y las siguientes van al mismo extra`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            val serieId = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).getOrThrow()
            val extraId = dao.ejerciciosDeSesion().single().id

            repositorio.registrarSerie(sesionId, nueva(ejercicio = extraId, rir = null)).getOrThrow()

            // El null va explícito en el cuerpo (D-78): el backend lo toma como ejercicio extra.
            assertTrue(payloadDe(serieId).contains("\"ejercicioRutinaId\":null"))
            val payload = json.decodeFromString<SerieRegistradaPayload>(payloadDe(serieId))
            assertEquals("ej-dominadas", payload.serie.ejercicioId)
            assertEquals(serieId, payload.serie.id)
            assertEquals(listOf("ej-dominadas", "ej-dominadas"), dao.series().map { it.ejercicioId })
            assertTrue(dao.series().all { it.ejercicioRutinaId == null })
            assertEquals(listOf(extraId), dao.ejerciciosDeSesion().map { it.id })
            assertEquals(EstadoEnvioSerie.PENDIENTE, repositorio.observarSeries(sesionId).first().first().envio)
        }

    @Test
    fun `si la serie del extra nuevo no se puede guardar no queda el extra y reintentar no lo duplica`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            val filasAntes = outboxDao.filas()
            val conKeystoreRoto = crearRepositorio(cifrador = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

            assertTrue(
                repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 0, null).exceptionOrNull()
                    is ErrorDeEntrenamiento.RepeticionesFueraDeRango,
            )
            assertTrue(
                repositorio.registrarSerieDeExtraNuevo(sesionId, "no-esta", 4_000, 12, null).exceptionOrNull()
                    is ErrorDeEntrenamiento.EjercicioNoEncontrado,
            )
            assertTrue(
                conKeystoreRoto.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).exceptionOrNull()
                    is ErrorDeEntrenamiento.NoSePudoGuardar,
            )
            assertTrue(dao.ejerciciosDeSesion().isEmpty())
            assertTrue(dao.series().isEmpty())
            assertEquals(filasAntes, outboxDao.filas())

            val serieId = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).getOrThrow()

            assertEquals(1, dao.ejerciciosDeSesion().size)
            assertEquals(listOf(serieId), dao.series().map { it.id })
            assertEquals(1, outboxDao.filas().count { it.entidadId == serieId })
        }

    @Test
    fun `deshacer la unica serie de un extra lo saca de la sesion en la misma transaccion`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val serieId = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).getOrThrow()
        val transaccionesAntes = transaccion.cantidad

        repositorio.deshacerSerie(serieId).getOrThrow()

        assertEquals(transaccionesAntes + 1, transaccion.cantidad)
        assertTrue(dao.ejerciciosDeSesion().isEmpty())
        assertTrue(dao.series().isEmpty())
        assertEquals(listOf("er-press", "er-remo"), repositorio.observarSesion(sesionId).first()!!.ejercicios.map { it.id })
        // Ya no está en la sesión: se puede elegir para cambiar un planificado.
        assertTrue(repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-dominadas").isSuccess)
    }

    @Test
    fun `deshacer una serie de un extra que tiene otras o de un reemplazo no saca el ejercicio`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val extraId = sumarExtra(sesionId, "ej-dominadas")
        val segunda = repositorio.registrarSerie(sesionId, nueva(ejercicio = extraId, rir = null)).getOrThrow()
        repositorio.reemplazarEjercicio(sesionId, "er-remo", "ej-aperturas").getOrThrow()
        val delReemplazo = repositorio.registrarSerie(sesionId, nueva(ejercicio = "er-remo", rir = null)).getOrThrow()

        repositorio.deshacerSerie(segunda).getOrThrow()
        repositorio.deshacerSerie(delReemplazo).getOrThrow()

        // El reemplazo con 0 series sigue guardado en la sesión (D-98).
        assertEquals(setOf(extraId, "er-remo"), dao.ejerciciosDeSesion().map { it.ejercicioRutinaId ?: it.id }.toSet())
    }

    @Test
    fun `un extra sin series que quedo de antes no impide cambiar ni sumar su ejercicio y se descarta`() =
        runTest(dispatcher) {
            val sesionId = iniciar()
            fun huerfano(id: String, ejercicioId: String) = EjercicioDeSesionEntity(
                id = id, entrenamientoId = sesionId, alumnoId = ID_ALUMNO, ejercicioId = ejercicioId, nombre = "Viejo",
                grupoMuscular = "Espalda", ejercicioRutinaId = null, orden = 2, seriesObjetivo = null, descansoSegundos = 90,
            )
            dao.insertarEjercicioDeSesion(huerfano("huerfano-1", "ej-dominadas"))
            dao.insertarEjercicioDeSesion(huerfano("huerfano-2", "ej-aperturas"))

            repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-dominadas").getOrThrow()
            repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-aperturas", 2_000, 10, null).getOrThrow()

            val filas = dao.ejerciciosDeSesion()
            assertEquals(listOf("ej-dominadas"), filas.filter { it.ejercicioRutinaId == "er-press" }.map { it.ejercicioId })
            val extra = filas.single { it.ejercicioRutinaId == null }
            assertEquals("ej-aperturas", extra.ejercicioId)
            assertTrue(extra.id !in setOf("huerfano-1", "huerfano-2"))
        }

    @Test
    fun `con series no se puede reemplazar y no cambia nada`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repositorio.registrarSerie(sesionId, nueva(ejercicio = "er-press")).getOrThrow()

        val resultado = repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-aperturas")

        assertTrue(resultado.exceptionOrNull() is ErrorDeEntrenamiento.EjercicioConSeries)
        assertTrue(dao.ejerciciosDeSesion().isEmpty())
        // El otro, sin series, sí se puede.
        assertTrue(repositorio.reemplazarEjercicio(sesionId, "er-remo", "ej-aperturas").isSuccess)
    }

    @Test
    fun `un ejercicio que ya esta en la sesion no se repite`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val extraId = sumarExtra(sesionId, "ej-dominadas")
        val filasAntes = dao.ejerciciosDeSesion()
        val seriesAntes = dao.series()

        val casos = listOf(
            // Reemplazar por otro planificado del día o por un extra.
            repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-remo"),
            repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-dominadas"),
            // Sumar como extra uno del día o un extra que ya está.
            repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-press", 4_000, 12, null).map { },
            repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).map { },
        )

        for (resultado in casos) assertTrue("$resultado", resultado.exceptionOrNull() is ErrorDeEntrenamiento.EjercicioYaEnLaSesion)
        assertEquals(filasAntes, dao.ejerciciosDeSesion())
        assertEquals(seriesAntes, dao.series())
        assertEquals(extraId, dao.ejerciciosDeSesion().single().id)
    }

    @Test
    fun `volver al ejercicio planificado borra el reemplazo y reemplazar otra vez deja uno solo`() = runTest(dispatcher) {
        val sesionId = iniciar()
        repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-aperturas").getOrThrow()

        repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-dominadas").getOrThrow()
        assertEquals(listOf("ej-dominadas"), dao.ejerciciosDeSesion().map { it.ejercicioId })

        repositorio.reemplazarEjercicio(sesionId, "er-press", "ej-press").getOrThrow()
        assertTrue(dao.ejerciciosDeSesion().isEmpty())
        assertEquals(
            OrigenDeEjercicio.PLANIFICADO,
            repositorio.observarSesion(sesionId).first()!!.ejercicios.first().origen,
        )
    }

    @Test
    fun `solo se reemplaza un planificado del dia por un ejercicio del catalogo guardado`() = runTest(dispatcher) {
        val sesionId = iniciar()
        val extraId = sumarExtra(sesionId, "ej-dominadas")

        assertTrue(
            repositorio.reemplazarEjercicio(sesionId, "er-sentadilla", "ej-aperturas").exceptionOrNull()
                is ErrorDeEntrenamiento.EjercicioFueraDelDia,
        )
        assertTrue(
            repositorio.reemplazarEjercicio(sesionId, extraId, "ej-aperturas").exceptionOrNull()
                is ErrorDeEntrenamiento.EjercicioFueraDelDia,
        )
        assertTrue(
            repositorio.reemplazarEjercicio(sesionId, "er-press", "no-esta").exceptionOrNull()
                is ErrorDeEntrenamiento.EjercicioNoEncontrado,
        )
        assertEquals(listOf(extraId), dao.ejerciciosDeSesion().map { it.id })
    }

    @Test
    fun `no se cambian ejercicios en una sesion finalizada, ajena o sin sesion de alumno`() = runTest(dispatcher) {
        val propia = iniciar()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        val ajena = repositorio.iniciar("otro-dia-1").getOrThrow()
        sesion.establecer(alumnoId = ID_ALUMNO)
        repositorio.finalizar(propia).getOrThrow()

        assertTrue(
            repositorio.reemplazarEjercicio(propia, "er-press", "ej-aperturas").exceptionOrNull()
                is ErrorDeEntrenamiento.EntrenamientoFinalizado,
        )
        suspend fun sumar(sesionId: String) = repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-aperturas", 4_000, 12, null)
        assertTrue(sumar(propia).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoFinalizado)
        assertTrue(
            repositorio.reemplazarEjercicio(ajena, "otro-er-press", "ej-aperturas").exceptionOrNull()
                is ErrorDeEntrenamiento.EntrenamientoNoEncontrado,
        )
        // La sesión de otro alumno no se encuentra aunque el id sea el correcto (regla 3).
        assertTrue(sumar(ajena).exceptionOrNull() is ErrorDeEntrenamiento.EntrenamientoNoEncontrado)
        sesion.establecer(alumnoId = null)
        assertTrue(sumar(propia).exceptionOrNull() is ErrorDeEntrenamiento.SinSesion)
        assertTrue(dao.ejerciciosDeSesion().isEmpty())
        assertTrue(dao.series().isEmpty())
    }

    @Test
    fun `los cambios de la sesion de otro alumno no se ven`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        val ajena = repositorio.iniciar("otro-dia-1").getOrThrow()
        repositorio.registrarSerieDeExtraNuevo(ajena, "ej-dominadas", 4_000, 12, null).getOrThrow()
        sesion.establecer(alumnoId = ID_ALUMNO)

        assertNull(repositorio.observarSesion(ajena).first())
        assertEquals(ID_OTRO_ALUMNO, dao.ejerciciosDeSesion().single().alumnoId)
    }

    @Test
    fun `la sesion en curso emite de nuevo con cada extra`() = runTest(dispatcher) {
        val sesionId = iniciar()

        repositorio.observarEnCurso().test {
            assertEquals(2, awaitItem()!!.ejercicios.size)
            repositorio.registrarSerieDeExtraNuevo(sesionId, "ej-dominadas", 4_000, 12, null).getOrThrow()
            assertEquals("ej-dominadas", awaitItem()!!.ejercicios.last().ejercicioId)
        }
    }

    /** [FakeEntrenamientoDao] que falla si se escribe fuera de una transacción. */
    private class EntrenamientoDaoQueExigeTransaccion(
        private val real: FakeEntrenamientoDao,
        private val transaccion: TransaccionRegistrada,
    ) : EntrenamientoDao by real {
        private fun exigir() = check(transaccion.abiertas > 0) { "Escritura fuera de una transacción" }

        override suspend fun insertarEntrenamiento(entrenamiento: EntrenamientoEntity) =
            exigir().also { real.insertarEntrenamiento(entrenamiento) }
        override suspend fun insertarSerie(serie: SerieEntity) = exigir().also { real.insertarSerie(serie) }
        override suspend fun finalizar(id: String, alumnoId: String, finalizadoEnMillis: Long): Int =
            exigir().let { real.finalizar(id, alumnoId, finalizadoEnMillis) }
        override suspend fun borrarSerie(id: String, alumnoId: String): Int = exigir().let { real.borrarSerie(id, alumnoId) }
        override suspend fun insertarEjercicioDeSesion(ejercicio: EjercicioDeSesionEntity) =
            exigir().also { real.insertarEjercicioDeSesion(ejercicio) }
        override suspend fun borrarReemplazo(entrenamientoId: String, alumnoId: String, ejercicioRutinaId: String): Int =
            exigir().let { real.borrarReemplazo(entrenamientoId, alumnoId, ejercicioRutinaId) }
        override suspend fun borrarExtraSinSeries(entrenamientoId: String, alumnoId: String, ejercicioId: String): Int =
            exigir().let { real.borrarExtraSinSeries(entrenamientoId, alumnoId, ejercicioId) }
    }

    /** [FakeOutboxDao] que falla si la cola se escribe fuera de una transacción. */
    private class OutboxDaoQueExigeTransaccion(
        private val real: FakeOutboxDao,
        private val transaccion: TransaccionRegistrada,
    ) : OutboxDao by real {
        private fun exigir() = check(transaccion.abiertas > 0) { "Escritura de la cola fuera de una transacción" }

        override suspend fun insertar(fila: OutboxEntity) = exigir().also { real.insertar(fila) }
        override suspend fun borrarRetenida(
            alumnoId: String,
            entidadId: String,
            ahoraMillis: Long,
            margenMillis: Long,
            retencionMaximaMillis: Long,
        ): Int = exigir().let { real.borrarRetenida(alumnoId, entidadId, ahoraMillis, margenMillis, retencionMaximaMillis) }
    }
}
