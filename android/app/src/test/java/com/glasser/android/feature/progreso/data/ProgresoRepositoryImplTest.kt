package com.glasser.android.feature.progreso.data

import app.cash.turbine.test
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.sync.CifradorDeCola
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ResultadoProceso
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.testutil.FakeCompresorDeFotos
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeConsentimientoLocalDao
import com.glasser.android.testutil.FakeFotoProgresoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeProgresoApi
import com.glasser.android.testutil.FakeRegistroPesoDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.respuestaVacia
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.security.ProviderException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response

/**
 * Peso y fotos offline first (D-128 a D-133): Room y cola en una transacción, reemplazo del mismo día que
 * retira el envío pendiente, validaciones del cliente, compresión y archivo por UUID, borrado en línea con la
 * cola quieta, refresco que no pisa lo pendiente y descarga bajo demanda. La cola es la real
 * ([ProcesadorOutbox]) con la API falsa, así se ve el orden de los envíos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProgresoRepositoryImplTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val outboxDao = FakeOutboxDao()
    private val pesoDao = FakeRegistroPesoDao(outboxDao)
    private val fotoDao = FakeFotoProgresoDao(outboxDao)
    private val transaccion = TransaccionRegistrada()
    private val programador = FakeProgramadorSync()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private val api = FakeProgresoApi()
    private val compresor = FakeCompresorDeFotos()
    private val conectividad = FakeConectividad()
    private val consentimientoLocal = FakeConsentimientoLocalDao()
    private val ahora = Instant.parse("2026-10-30T15:00:00.123Z")
    private val hoy: LocalDate = ahora.atZone(ZoneId.systemDefault()).toLocalDate()
    private val directorio: File get() = File(carpeta.root, "progreso")
    private val almacen by lazy { AlmacenDeFotos(directorio) }
    private val procesador by lazy {
        ProcesadorOutbox(
            dao = outboxDao,
            sesion = sesion,
            manejadores = setOf(ManejadorPesoRegistrado(api, json), ManejadorFotoSubida(api, almacen, json)),
            cifrador = cifrador,
            json = json,
            reloj = { ahora },
            io = dispatcher,
        )
    }

    /** Programaciones hechas con una transacción abierta: siempre tiene que quedar vacía. */
    private val programadoDentro = mutableListOf<String>()

    init {
        programador.alLlamar = { if (transaccion.abiertas > 0) programadoDentro += "programado dentro" }
    }

    private fun crearRepositorio(cifrador: CifradorDeCola = this.cifrador) = ProgresoRepositoryImpl(
        pesoDao = pesoDao,
        fotoDao = fotoDao,
        transaccion = transaccion,
        cola = ColaDeSalida(outboxDao, cifrador),
        procesador = procesador,
        programador = programador,
        sesion = sesion,
        api = api,
        almacen = almacen,
        compresor = compresor,
        conectividad = conectividad,
        consentimientoLocalDao = consentimientoLocal,
        json = json,
        reloj = { ahora },
        io = dispatcher,
    )

    private val repositorio by lazy { crearRepositorio() }

    private fun payloadDe(entidadId: String): String = cifrador.descifrar(outboxDao.filas().single { it.entidadId == entidadId })!!

    private suspend fun registrar(kg: String, fecha: LocalDate = hoy): Result<String> = repositorio.registrarPeso(fecha, BigDecimal(kg))

    // ---- Registrar peso ----

    @Test
    fun registrarGuardaElPesoYSuFilaEnUnaTransaccionYProgramaElEnvioDespues() = runTest(dispatcher) {
        val id = registrar("72.5").getOrThrow()

        assertEquals(1, transaccion.cantidad)
        assertEquals(listOf(RegistroPesoEntity(id, ID_ALUMNO, hoy.toString(), 725)), pesoDao.pesos())
        val fila = outboxDao.filas().single()
        assertEquals(OperacionDeProgreso.TIPO_PESO_REGISTRADO, fila.tipoOperacion)
        assertEquals(OperacionDeProgreso.ENTIDAD_PESO, fila.entidad)
        assertEquals(id, fila.entidadId)
        assertEquals(ID_ALUMNO, fila.alumnoId)
        // Sin retención: un peso no se deshace desde la cola.
        assertNull(fila.elegibleDesdeMillis)
        assertEquals("""{"fecha":"$hoy","cuerpo":{"id":"$id","kg":72.5}}""", payloadDe(id))
        assertFalse(fila.payload.contains("72.5"))
        assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas.toList())
        assertEquals(emptyList<String>(), programadoDentro)
    }

    @Test
    fun elMismoDiaSeReemplazaConUnIdNuevoYRetiraElEnvioPendienteDelAnterior() = runTest(dispatcher) {
        val ayer = registrar("70", hoy.minusDays(1)).getOrThrow()
        val primero = registrar("72.5").getOrThrow()

        val segundo = registrar("72").getOrThrow()

        assertTrue(primero != segundo)
        assertEquals(
            setOf(RegistroPesoEntity(ayer, ID_ALUMNO, hoy.minusDays(1).toString(), 700), RegistroPesoEntity(segundo, ID_ALUMNO, hoy.toString(), 720)),
            pesoDao.pesos().toSet(),
        )
        assertEquals(listOf(ayer, segundo), outboxDao.filas().map { it.entidadId })
        assertEquals("""{"fecha":"$hoy","cuerpo":{"id":"$segundo","kg":72.0}}""", payloadDe(segundo))
    }

    @Test
    fun unReemplazoMientrasElAnteriorEstaEnVueloSaleDespuesYNingunReintentoLoPisa() = runTest(dispatcher) {
        val primero = registrar("72.5").getOrThrow()
        var segundo: String? = null
        // Mientras el primero está en vuelo, el alumno cambia el peso del día.
        api.alRegistrarPeso = { _, cuerpo -> if (cuerpo.id == primero && segundo == null) segundo = registrar("71.5").getOrThrow() }

        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        // El backend recibe primero el viejo y después el nuevo: gana el nuevo (D-114). La cola quedó vacía.
        assertEquals(listOf(primero to 725, segundo to 715), api.pesosEnviados.map { it.second.id to it.second.kg })
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertEquals(listOf(segundo), pesoDao.pesos().map { it.id })
    }

    @Test
    fun unReemplazoDespuesDeUnEnvioFallidoMandaSoloElIdVigente() = runTest(dispatcher) {
        val primero = registrar("72.5").getOrThrow()
        api.alRegistrarPeso = { _, _ -> throw IOException("sin red") }
        assertEquals(ResultadoProceso.Reintentar, procesador.procesar())

        val segundo = registrar("72").getOrThrow()
        api.alRegistrarPeso = { _, _ -> }
        assertEquals(ResultadoProceso.Terminado, procesador.procesar())

        // El primero pudo haber llegado (respuesta perdida), pero nunca se reenvía después del segundo.
        assertEquals(listOf(primero, segundo), api.pesosEnviados.map { it.second.id })
        assertEquals(emptyList<Any>(), outboxDao.filas())
    }

    @Test
    fun losKgYLaFechaSeValidanAntesDeEscribir() = runTest(dispatcher) {
        assertTrue(registrar("72.55").exceptionOrNull() is ErrorDeProgreso.PesoConDemasiadosDecimales)
        assertTrue(registrar("19.9").exceptionOrNull() is ErrorDeProgreso.PesoFueraDeRango)
        assertTrue(registrar("72", hoy.minusDays(8)).exceptionOrNull() is ErrorDeProgreso.FechaFueraDeRango)
        assertTrue(registrar("72", hoy.plusDays(1)).exceptionOrNull() is ErrorDeProgreso.FechaFueraDeRango)
        assertTrue(registrar("72", hoy.minusDays(7)).isSuccess)

        assertEquals(1, transaccion.cantidad)
        assertEquals(1, outboxDao.filas().size)
    }

    @Test
    fun sinSesionNoSeGuardaNada() = runTest(dispatcher) {
        sesion.establecer(alumnoId = null)

        assertTrue(registrar("72").exceptionOrNull() is ErrorDeProgreso.SinSesion)
        assertEquals(0, transaccion.cantidad)
        assertEquals(emptyList<Any>(), programador.llamadas.toList())
    }

    @Test
    fun unFalloDelKeystoreNoGuardaNadaNiProgramaElEnvio() = runTest(dispatcher) {
        val conKeystoreRoto = crearRepositorio(CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        val resultado = conKeystoreRoto.registrarPeso(hoy, BigDecimal("72"))

        assertTrue(resultado.exceptionOrNull() is ErrorDeProgreso.NoSePudoGuardar)
        assertEquals(emptyList<Any>(), pesoDao.pesos())
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertEquals(emptyList<Any>(), programador.llamadas.toList())
    }

    // ---- Lectura del peso ----

    @Test
    fun elPesoSeLeeDeRoomConSuEstadoYCambiaCuandoLaColaLoEnvia() = runTest(dispatcher) {
        registrar("74", hoy.minusDays(6)).getOrThrow()
        registrar("72.5").getOrThrow()

        repositorio.observarPeso().test {
            val pendiente = awaitItem()
            assertEquals(listOf(725, 740), pendiente.historial.map { it.decimasKg })
            assertEquals(listOf(EstadoDePeso.PENDIENTE, EstadoDePeso.PENDIENTE), pendiente.historial.map { it.estado })
            assertEquals(-15, pendiente.variacionDesdeInicioDecimas)

            procesador.procesar()

            assertEquals(EstadoDePeso.ENVIADO, expectMostRecentItem().actual?.estado)
        }
    }

    @Test
    fun cadaCuentaVeSoloSusPesosYSinSesionNoHayNada() = runTest(dispatcher) {
        pesoDao.insertar(listOf(RegistroPesoEntity("p-otro", ID_OTRO_ALUMNO, hoy.toString(), 800)))
        registrar("72").getOrThrow()

        assertEquals(listOf(720), repositorio.observarPeso().first().historial.map { it.decimasKg })
        sesion.establecer(alumnoId = null)
        assertNull(repositorio.observarPeso().first().actual)
    }

    // ---- Guardar foto ----

    @Test
    fun guardarFotoComprimeGuardaElArchivoConSuUuidYEncolaSoloElIdYLaFecha() = runTest(dispatcher) {
        compresor.resultado = FotoPreparada.Lista(byteArrayOf(4, 5, 6, 7))

        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()

        assertEquals(listOf(URI), compresor.uris.toList())
        assertEquals(File(directorio, "$id.jpg"), almacen.archivo(id))
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), almacen.archivo(id).readBytes())
        assertEquals(listOf("$id.jpg"), directorio.list()!!.toList())
        assertEquals(listOf(FotoProgresoEntity(id, ID_ALUMNO, hoy.toString(), ahora.toEpochMilli(), 4L)), fotoDao.fotos())
        val fila = outboxDao.filas().single()
        assertEquals(OperacionDeProgreso.TIPO_FOTO_SUBIDA, fila.tipoOperacion)
        assertEquals(OperacionDeProgreso.ENTIDAD_FOTO, fila.entidad)
        assertEquals(id, fila.entidadId)
        assertEquals("""{"id":"$id","fecha":"$hoy"}""", payloadDe(id))
        assertEquals(1, transaccion.cantidad)
        assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas.toList())
        assertEquals(emptyList<String>(), programadoDentro)
    }

    @Test
    fun laFotoSeVePendienteConSuArchivoYSubidaCuandoLaColaLaEnvia() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()

        repositorio.observarFotos().test {
            val pendiente = awaitItem().single()
            assertEquals(EstadoDeFoto.PENDIENTE_DE_SUBIDA, pendiente.estado)
            assertEquals(almacen.archivo(id).path, pendiente.rutaLocal)
            assertEquals(ahora, pendiente.creadaEn)

            procesador.procesar()

            assertEquals(EstadoDeFoto.SUBIDA, expectMostRecentItem().single().estado)
        }
        assertEquals(listOf(id), api.subidas.map { it.id })
    }

    @Test
    fun unaImagenIlegibleODemasiadoGrandeNoGuardaNada() = runTest(dispatcher) {
        compresor.resultado = FotoPreparada.Ilegible
        assertTrue(repositorio.guardarFoto(hoy, URI).exceptionOrNull() is ErrorDeProgreso.ImagenIlegible)
        compresor.resultado = FotoPreparada.DemasiadoGrande
        assertTrue(repositorio.guardarFoto(hoy, URI).exceptionOrNull() is ErrorDeProgreso.FotoDemasiadoGrande)

        assertEquals(emptyList<Any>(), fotoDao.fotos())
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertFalse(directorio.exists())
        assertEquals(emptyList<Any>(), programador.llamadas.toList())
    }

    @Test
    fun soloSeAceptaUnaFotoDeUnProveedorDeContenido() = runTest(dispatcher) {
        for (uri in listOf("file:///data/data/com.glasser.android/files/datastore/sesion.preferences_pb", "/sdcard/foto.jpg", "https://x/y.jpg")) {
            assertTrue(uri, repositorio.guardarFoto(hoy, uri).exceptionOrNull() is ErrorDeProgreso.OrigenNoPermitido)
        }
        assertEquals(emptyList<String>(), compresor.uris.toList())
        assertEquals(emptyList<Any>(), fotoDao.fotos())

        assertTrue(repositorio.guardarFoto(hoy, "CONTENT://media/picker/0/foto/2").isSuccess)
    }

    @Test
    fun unaFechaFuturaOElTopeDeFotosNiSiquieraComprimen() = runTest(dispatcher) {
        assertTrue(repositorio.guardarFoto(hoy.plusDays(1), URI).exceptionOrNull() is ErrorDeProgreso.FechaFueraDeRango)
        fotoDao.insertar((1..100).map { FotoProgresoEntity(uuid(it), ID_ALUMNO, "2026-01-01", 0L, null) })

        assertTrue(repositorio.guardarFoto(hoy, URI).exceptionOrNull() is ErrorDeProgreso.LimiteDeFotos)

        assertEquals(emptyList<String>(), compresor.uris.toList())
        assertEquals(100, fotoDao.fotos().size)
    }

    @Test
    fun siLaFilaNoSePuedeCifrarSeBorraElArchivo() = runTest(dispatcher) {
        val conKeystoreRoto = crearRepositorio(CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        val resultado = conKeystoreRoto.guardarFoto(hoy, URI)

        assertTrue(resultado.exceptionOrNull() is ErrorDeProgreso.NoSePudoGuardar)
        assertEquals(emptyList<String>(), directorio.list()!!.toList())
        assertEquals(emptyList<Any>(), fotoDao.fotos())
        assertEquals(emptyList<Any>(), programador.llamadas.toList())
    }

    // ---- Borrar peso ----

    @Test
    fun borrarUnPesoSinRedFallaAlInstanteSinTocarNada() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        conectividad.conectado = false

        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.SinConexion)

        assertEquals(emptyList<String>(), api.borradosDePeso.toList())
        assertEquals(1, pesoDao.pesos().size)
        assertEquals(1, outboxDao.filas().size)
    }

    @Test
    fun borrarUnPesoVaAlBackendYDespuesLoSacaDeRoomYDeLaCola() = runTest(dispatcher) {
        registrar("72", hoy.minusDays(1)).getOrThrow()
        registrar("72.5").getOrThrow()

        assertTrue(repositorio.borrarPeso(hoy).isSuccess)

        assertEquals(listOf(hoy.toString()), api.borradosDePeso.toList())
        assertEquals(listOf(hoy.minusDays(1).toString()), pesoDao.pesos().map { it.fecha })
        assertEquals(1, outboxDao.filas().size)
    }

    @Test
    fun un404AlBorrarEsQueYaNoEstabaYUn500NoTocaNada() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        api.alBorrarPeso = { respuestaVacia(500) }
        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.Inesperado)
        assertEquals(1, pesoDao.pesos().size)

        api.alBorrarPeso = { throw IOException("se cortó") }
        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.SinConexion)
        assertEquals(1, pesoDao.pesos().size)

        api.alBorrarPeso = { respuestaVacia(404) }
        assertTrue(repositorio.borrarPeso(hoy).isSuccess)
        assertEquals(emptyList<Any>(), pesoDao.pesos())
        assertEquals(emptyList<Any>(), outboxDao.filas())
    }

    @Test
    fun siElAlumnoCambiaElPesoDelDiaMientrasVuelveElBorradoElNuevoQuedaEncolado() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        var nuevo: String? = null
        api.alBorrarPeso = {
            nuevo = registrar("71.5").getOrThrow()
            Response.success(204, Unit)
        }

        assertTrue(repositorio.borrarPeso(hoy).isSuccess)

        assertEquals(listOf(RegistroPesoEntity(nuevo!!, ID_ALUMNO, hoy.toString(), 715)), pesoDao.pesos())
        assertEquals(listOf(nuevo), outboxDao.filas().map { it.entidadId })
    }

    @Test
    fun unPesoQueNoEstaEnElCelularNoSeBorra() = runTest(dispatcher) {
        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.NoEncontrado)
        assertEquals(emptyList<String>(), api.borradosDePeso.toList())
    }

    @Test
    fun elBorradoEsperaAQueTermineElEnvioEnVueloDelMismoDia() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        val eventos = mutableListOf<String>()
        val liberar = CompletableDeferred<Unit>()
        api.alRegistrarPeso = { _, _ ->
            eventos += "envío empieza"
            liberar.await()
            eventos += "envío termina"
        }
        api.alBorrarPeso = {
            eventos += "borrado"
            Response.success(204, Unit)
        }

        val envio = async { procesador.procesar() }
        val borrado = async { repositorio.borrarPeso(hoy) }
        liberar.complete(Unit)

        assertEquals(ResultadoProceso.Terminado, envio.await())
        assertTrue(borrado.await().isSuccess)
        // El DELETE nunca llega antes que el PUT en vuelo: el peso no puede reaparecer en el backend.
        assertEquals(listOf("envío empieza", "envío termina", "borrado"), eventos)
        assertEquals(emptyList<Any>(), pesoDao.pesos())
    }

    // ---- Borrar foto ----

    @Test
    fun sinRedNoSeBorraNiUnaFotoQueLaColaNuncaIntentoSubir() = runTest(dispatcher) {
        // Una subida cortada a mitad puede haber llegado al backend aunque la fila parezca sin enviar (D-132).
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        conectividad.conectado = false

        assertTrue(repositorio.borrarFoto(id).exceptionOrNull() is ErrorDeProgreso.SinConexion)

        assertEquals(emptyList<String>(), api.borradosDeFoto.toList())
        assertEquals(1, fotoDao.fotos().size)
        assertEquals(1, outboxDao.filas().size)
        assertTrue(almacen.archivo(id).isFile)
    }

    @Test
    fun unaFotoSinSubirTambienPideElBorradoAlBackendYUn404EsExito() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        api.alBorrarFoto = { respuestaVacia(404) }

        assertTrue(repositorio.borrarFoto(id).isSuccess)
        assertEquals(listOf(id), api.borradosDeFoto.toList())
        assertEquals(emptyList<Any>(), fotoDao.fotos())
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertFalse(almacen.archivo(id).exists())
    }

    @Test
    fun unaFotoSubidaSeBorraEnElBackendYEnElCelular() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        procesador.procesar()

        assertTrue(repositorio.borrarFoto(id).isSuccess)

        assertEquals(listOf(id), api.borradosDeFoto.toList())
        assertEquals(emptyList<Any>(), fotoDao.fotos())
        assertFalse(almacen.archivo(id).exists())
        assertTrue(repositorio.borrarFoto(id).exceptionOrNull() is ErrorDeProgreso.NoEncontrado)
    }

    @Test
    fun unErrorDelBackendAlBorrarUnaFotoNoTocaNada() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        api.alBorrarFoto = { respuestaVacia(500) }

        assertTrue(repositorio.borrarFoto(id).exceptionOrNull() is ErrorDeProgreso.Inesperado)

        assertEquals(1, fotoDao.fotos().size)
        assertEquals(1, outboxDao.filas().size)
        assertTrue(almacen.archivo(id).isFile)
    }

    // ---- Refresco ----

    @Test
    fun elRefrescoTraeNoventaDiasYNoPisaLosPesosConFilaEnLaCola() = runTest(dispatcher) {
        val pendiente = registrar("72.5").getOrThrow()
        pesoDao.insertar(
            listOf(
                RegistroPesoEntity(uuid(1), ID_ALUMNO, hoy.minusDays(3).toString(), 740),
                RegistroPesoEntity(uuid(2), ID_ALUMNO, hoy.minusDays(200).toString(), 800),
            ),
        )
        var rango: Pair<String, String>? = null
        api.alListarPesos = { desde, hasta ->
            rango = desde to hasta
            listOf(
                RegistroPesoResponseDto(uuid(3), hoy.minusDays(5).toString(), 745),
                // El valor viejo de hoy, que el backend todavía tiene: no pisa el pendiente.
                RegistroPesoResponseDto(uuid(4), hoy.toString(), 730),
            )
        }

        assertTrue(repositorio.refrescar().isSuccess)

        assertEquals(hoy.minusDays(90).toString() to hoy.plusDays(1).toString(), rango)
        assertEquals(
            setOf(
                RegistroPesoEntity(pendiente, ID_ALUMNO, hoy.toString(), 725),
                RegistroPesoEntity(uuid(3), ID_ALUMNO, hoy.minusDays(5).toString(), 745),
                // Fuera de la ventana: no se toca.
                RegistroPesoEntity(uuid(2), ID_ALUMNO, hoy.minusDays(200).toString(), 800),
            ),
            pesoDao.pesos().toSet(),
        )
        assertEquals(listOf(pendiente), outboxDao.filas().map { it.entidadId })
    }

    @Test
    fun elRefrescoDeFotosSumaLasNuevasSinArchivoYBorraLasQueYaNoEstan() = runTest(dispatcher) {
        val pendiente = repositorio.guardarFoto(hoy, URI).getOrThrow()
        almacen.guardar(uuid(1), byteArrayOf(1))
        almacen.guardar(uuid(2), byteArrayOf(2))
        fotoDao.insertar(
            listOf(
                FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, 1L),
                FotoProgresoEntity(uuid(2), ID_ALUMNO, "2026-10-02", 2L, 1L),
            ),
        )
        api.alListarFotos = {
            listOf(
                FotoProgresoResponseDto(uuid(1), "2026-10-01", "2026-10-01T10:00:00Z"),
                FotoProgresoResponseDto(uuid(3), "2026-10-03", "2026-10-03T10:00:00Z"),
            )
        }

        assertTrue(repositorio.refrescar().isSuccess)

        val porId = fotoDao.fotos().associateBy { it.id }
        assertEquals(setOf(pendiente, uuid(1), uuid(3)), porId.keys)
        // La que ya estaba conserva su archivo; la nueva llega sin archivo; la borrada en otro lado se va con el suyo.
        assertEquals(1L, porId.getValue(uuid(1)).bytesLocal)
        assertNull(porId.getValue(uuid(3)).bytesLocal)
        assertTrue(almacen.archivo(uuid(1)).isFile)
        assertFalse(almacen.archivo(uuid(2)).exists())
        assertTrue(almacen.archivo(pendiente).isFile)
        val remota = repositorio.observarFotos().first().single { it.id == uuid(3) }
        assertNull(remota.rutaLocal)
        assertEquals(EstadoDeFoto.SUBIDA, remota.estado)
    }

    @Test
    fun elRefrescoBarreLosArchivosHuerfanosYConservaLosDeOtrasCuentas() = runTest(dispatcher) {
        // Una foto pendiente de otra cuenta del celular: su archivo se conserva.
        almacen.guardar(uuid(1), byteArrayOf(1))
        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_OTRO_ALUMNO, "2026-10-01", 1L, 1L)))
        // Huérfanos: un JPEG sin fila y un temporal de una escritura cortada.
        almacen.guardar(uuid(2), byteArrayOf(2))
        File(directorio, "foto-123.tmp").writeBytes(byteArrayOf(3))

        assertTrue(repositorio.refrescar().isSuccess)

        assertEquals(listOf("${uuid(1)}.jpg"), directorio.list()!!.toList())
    }

    @Test
    fun unRefrescoFallidoDejaRoomComoEstaba() = runTest(dispatcher) {
        pesoDao.insertar(listOf(RegistroPesoEntity(uuid(1), ID_ALUMNO, hoy.toString(), 740)))

        api.alListarPesos = { _, _ -> throw IOException("sin red") }
        assertTrue(repositorio.refrescar().exceptionOrNull() is ErrorDeProgreso.SinConexion)
        api.alListarPesos = { _, _ -> throw errorHttp(500, "ERROR_INTERNO") }
        assertTrue(repositorio.refrescar().exceptionOrNull() is ErrorDeProgreso.Inesperado)
        // Un id que no es UUID: la respuesta entera se descarta.
        api.alListarPesos = { _, _ -> emptyList() }
        api.alListarFotos = { listOf(FotoProgresoResponseDto("../x", "2026-10-01", "2026-10-01T10:00:00Z")) }
        assertTrue(repositorio.refrescar().exceptionOrNull() is ErrorDeProgreso.Inesperado)

        assertEquals(listOf(uuid(1)), pesoDao.pesos().map { it.id })
        assertEquals(0, transaccion.cantidad)
    }

    @Test
    fun siLaSesionCambiaDuranteElRefrescoNoSeEscribeNada() = runTest(dispatcher) {
        api.alListarPesos = { _, _ ->
            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            listOf(RegistroPesoResponseDto(uuid(1), hoy.toString(), 740))
        }

        assertTrue(repositorio.refrescar().exceptionOrNull() is ErrorDeProgreso.SinSesion)
        assertEquals(emptyList<Any>(), pesoDao.pesos())
    }

    // ---- Descarga ----

    @Test
    fun descargarUnaFotoRemotaGuardaElArchivoYLaAnota() = runTest(dispatcher) {
        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, null)))
        api.alDescargar = { Response.success(byteArrayOf(9, 8, 7).toResponseBody("image/jpeg".toMediaType())) }

        assertTrue(repositorio.descargarFoto(uuid(1)).isSuccess)

        assertArrayEquals(byteArrayOf(9, 8, 7), almacen.archivo(uuid(1)).readBytes())
        assertEquals(3L, fotoDao.fotos().single().bytesLocal)
        assertEquals(almacen.archivo(uuid(1)).path, repositorio.observarFotos().first().single().rutaLocal)
        // Ya está en el celular: no se vuelve a pedir.
        assertTrue(repositorio.descargarFoto(uuid(1)).isSuccess)
        assertEquals(listOf(uuid(1)), api.descargas.toList())
    }

    @Test
    fun laDescargaFallaSinRedSi404OSiPasaDelTopeSinDejarArchivos() = runTest(dispatcher) {
        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, null)))

        conectividad.conectado = false
        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.SinConexion)
        conectividad.conectado = true
        api.alDescargar = { respuestaVacia(404) }
        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.NoEncontrado)
        api.alDescargar = { Response.success(ByteArray(5 * 1024 * 1024 + 1).toResponseBody("image/jpeg".toMediaType())) }
        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.Inesperado)

        assertFalse(almacen.archivo(uuid(1)).exists())
        assertNull(fotoDao.fotos().single().bytesLocal)
        assertTrue(repositorio.descargarFoto("no-es-de-nadie").exceptionOrNull() is ErrorDeProgreso.NoEncontrado)
    }

    @Test
    fun soloSeGuardaUnaRespuestaImageJpegYUnErrorCierraSuCuerpo() = runTest(dispatcher) {
        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, null)))
        val cuerpoHtml = CuerpoQueAvisaAlCerrar("text/html")
        api.alDescargar = { Response.success(cuerpoHtml.cuerpo) }

        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.Inesperado)
        assertTrue(cuerpoHtml.cerrado)
        assertFalse(almacen.archivo(uuid(1)).exists())

        val cuerpoDeError = CuerpoQueAvisaAlCerrar("application/json")
        api.alDescargar = { Response.error(500, cuerpoDeError.cuerpo) }

        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.Inesperado)
        assertTrue(cuerpoDeError.cerrado)
        assertNull(fotoDao.fotos().single().bytesLocal)
    }

    /** Un cuerpo de respuesta que anota si alguien lo cerró. */
    private class CuerpoQueAvisaAlCerrar(tipo: String) {
        var cerrado = false
            private set
        val cuerpo = object : ForwardingSource(Buffer().writeUtf8("{}")) {
            override fun close() {
                cerrado = true
                super.close()
            }
        }.buffer().asResponseBody(tipo.toMediaType(), 2)
    }

    @Test
    fun unaFotoBorradaMientrasBajabaNoDejaElArchivo() = runTest(dispatcher) {
        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, null)))
        api.alDescargar = {
            fotoDao.borrar(ID_ALUMNO, listOf(uuid(1)))
            Response.success(byteArrayOf(1).toResponseBody("image/jpeg".toMediaType()))
        }

        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.NoEncontrado)
        assertFalse(almacen.archivo(uuid(1)).exists())
    }

    @Test
    fun lasFilasEnErrorSeVenComoRechazadas() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        api.alSubirFoto = { throw errorHttp(409, "LIMITE_DE_FOTOS") }

        procesador.procesar()

        assertEquals(EstadoOutbox.ERROR, outboxDao.filas().single().estado)
        assertEquals(EstadoDeFoto.ERROR, repositorio.observarFotos().first().single { it.id == id }.estado)
    }

    // ---- Consentimiento (D-146) ----

    
    fun elConsentimientoSeLeeDeLaMarcaLocalDelAlumnoDeLaSesion() = runTest(dispatcher) {
        assertFalse(repositorio.observarConsentimiento().first())

        consentimientoLocal.insertarSiNoExiste(ConsentimientoLocalEntity(ID_ALUMNO, 1L))
        assertTrue(repositorio.observarConsentimiento().first())

        sesion.establecer()
        assertFalse(repositorio.observarConsentimiento().first())
    }

    
    fun unConsentimientoDeOtroAlumnoNoCuenta() = runTest(dispatcher) {
        consentimientoLocal.insertarSiNoExiste(ConsentimientoLocalEntity(ID_OTRO_ALUMNO, 1L))

        assertFalse(repositorio.observarConsentimiento().first())
    }

    
    fun un409ConsentimientoRequeridoAlBorrarUnPesoEsSinConsentimientoYNoTocaNada() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        api.alBorrarPeso = { respuestaConCodigo(409, "CONSENTIMIENTO_REQUERIDO") }

        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.SinConsentimiento)
        assertEquals(1, pesoDao.pesos().size)
    }

    
    fun un409ConsentimientoRequeridoAlBorrarUnaFotoEsSinConsentimiento() = runTest(dispatcher) {
        val id = repositorio.guardarFoto(hoy, URI).getOrThrow()
        api.alBorrarFoto = { respuestaConCodigo(409, "CONSENTIMIENTO_REQUERIDO") }

        assertTrue(repositorio.borrarFoto(id).exceptionOrNull() is ErrorDeProgreso.SinConsentimiento)
        assertEquals(1, fotoDao.fotos().size)
    }

    
    fun unConflictoConOtroCodigoOSinCuerpoSigueSiendoInesperado() = runTest(dispatcher) {
        registrar("72").getOrThrow()
        api.alBorrarPeso = { respuestaConCodigo(409, "OTRO_CONFLICTO") }
        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.Inesperado)

        api.alBorrarPeso = { respuestaVacia(409) }
        assertTrue(repositorio.borrarPeso(hoy).exceptionOrNull() is ErrorDeProgreso.Inesperado)
    }

    
    fun un409ConsentimientoRequeridoAlRefrescarOAlDescargarEsSinConsentimiento() = runTest(dispatcher) {
        api.alListarPesos = { _, _ -> throw errorHttp(409, "CONSENTIMIENTO_REQUERIDO") }
        assertTrue(repositorio.refrescar().exceptionOrNull() is ErrorDeProgreso.SinConsentimiento)

        fotoDao.insertar(listOf(FotoProgresoEntity(uuid(1), ID_ALUMNO, "2026-10-01", 1L, null)))
        api.alDescargar = { Response.error(409, """{"codigo":"CONSENTIMIENTO_REQUERIDO","mensaje":"x","detalles":[]}""".toResponseBody("application/json".toMediaType())) }
        assertTrue(repositorio.descargarFoto(uuid(1)).exceptionOrNull() is ErrorDeProgreso.SinConsentimiento)
    }

    private fun respuestaConCodigo(codigo: Int, codigoApi: String): Response<Unit> = Response.error(
        codigo,
        """{"codigo":"$codigoApi","mensaje":"x","detalles":[]}""".toResponseBody("application/json".toMediaType()),
    )

    private fun uuid(n: Int): String = "00000000-0000-4000-8000-%012d".format(n)

    private companion object {
        const val URI = "content://media/picker/0/foto/1"
    }
}
