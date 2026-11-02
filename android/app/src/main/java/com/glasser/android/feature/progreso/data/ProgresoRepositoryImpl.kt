package com.glasser.android.feature.progreso.data

import android.database.sqlite.SQLiteConstraintException
import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.ApiErrorDto
import com.glasser.android.core.network.apiError
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalDao
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.LimitesProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import com.glasser.android.feature.progreso.domain.decimasDeKg
import com.glasser.android.feature.progreso.domain.progresoDePeso
import com.glasser.android.feature.progreso.domain.validarFechaDeFoto
import com.glasser.android.feature.progreso.domain.validarFechaDePeso
import java.io.IOException
import java.math.BigDecimal
import java.security.GeneralSecurityException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response

/**
 * Peso y fotos de progreso offline first (reglas 1 a 3; D-128 a D-134).
 *
 * - Lecturas: flujos de Room filtrados por el alumnoId de la sesión, que se vuelven a armar si la sesión
 *   cambia. El estado de envío sale de la cola.
 * - [registrarPeso] y [guardarFoto] validan en el cliente con las reglas del backend (así una fila que se
 *   va a rechazar no entra a la cola) y, en una transacción que vuelve a leer la sesión, encolan la fila
 *   cifrada ([ColaDeSalida], D-74) y escriben Room. Al terminar la transacción, y nunca dentro, programan el
 *   envío. Nunca llaman a la red. Los ids son UUID v4 del dispositivo (D-44), la clave de idempotencia.
 * - Borrar y refrescar sí van a la red, con la cola quieta ([ProcesadorOutbox.conLaColaQuieta]): un envío en
 *   vuelo del mismo registro no puede llegar al backend después del borrado ni cruzarse con el refresco.
 * - "Hoy" es la fecha del [reloj] en la zona del celular; para el peso también se mira la de UTC (D-115).
 * - [archivos] ordena las escrituras de JPEG con el barrido de huérfanos del refresco: una foto que se está
 *   guardando tiene su archivo antes que su fila, y el barrido no puede borrarlo en ese medio (D-135).
 */
class ProgresoRepositoryImpl @Inject constructor(
    private val pesoDao: RegistroPesoDao,
    private val fotoDao: FotoProgresoDao,
    private val transaccion: TransactionRunner,
    private val cola: ColaDeSalida,
    private val procesador: ProcesadorOutbox,
    private val programador: ProgramadorSync,
    private val sesion: SesionActual,
    private val api: ProgresoApi,
    private val almacen: AlmacenDeFotos,
    private val compresor: CompresorDeFotos,
    private val conectividad: Conectividad,
    private val consentimientoLocalDao: ConsentimientoLocalDao,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ProgresoRepository {

    private val archivos = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarPeso(): Flow<ProgresoDePeso> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(progresoDePeso(emptyList()))
        } else {
            pesoDao.observar(alumnoId).map { filas -> progresoDePeso(filas.map { it.toDomain() }) }.flowOn(io)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarConsentimiento(): Flow<Boolean> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(false) else consentimientoLocalDao.observarAceptado(alumnoId)
    }

    override fun observarFotos(): Flow<List<FotoDeProgreso>> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(emptyList())
        } else {
            fotoDao.observar(alumnoId).map { filas -> filas.map { it.toDomain { id -> almacen.archivo(id).path } } }.flowOn(io)
        }
    }

    override suspend fun registrarPeso(fecha: LocalDate, kg: BigDecimal): Result<String> = withContext(io) {
        val decimas = decimasDeKg(kg).getOrElse { return@withContext Result.failure(it) }
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        val ahora = ahora()
        val hoyUtc = ahora.atOffset(ZoneOffset.UTC).toLocalDate()
        validarFechaDePeso(fecha, hoyLocal(ahora), hoyUtc)?.let { return@withContext Result.failure(it) }
        val fechaIso = fecha.toString()
        try {
            val id = transaccion {
                if (sesion.alumnoId() != alumnoId) throw ErrorDeProgreso.SinSesion()
                // Un peso por día (D-114): el anterior y su envío pendiente salen juntos, así un reintento
                // tardío con el id viejo nunca llega después del nuevo (D-129).
                pesoDao.delDia(alumnoId, fechaIso)?.let { anterior ->
                    cola.retirar(alumnoId, OperacionDeProgreso.TIPO_PESO_REGISTRADO, anterior.id)
                    pesoDao.borrarDelDia(alumnoId, fechaIso)
                }
                val id = UUID.randomUUID().toString()
                cola.encolar(
                    OutboxEntity.nueva(
                        alumnoId = alumnoId,
                        tipoOperacion = OperacionDeProgreso.TIPO_PESO_REGISTRADO,
                        entidad = OperacionDeProgreso.ENTIDAD_PESO,
                        entidadId = id,
                        payload = json.encodeToString(PesoRegistradoPayload(fechaIso, RegistrarPesoRequestDto(id, decimas))),
                        creadoEn = ahora,
                    ),
                )
                pesoDao.insertar(listOf(RegistroPesoEntity(id, alumnoId, fechaIso, decimas)))
                id
            }
            // Al terminar la transacción, nunca dentro: si se hubiera revertido, no habría nada que enviar.
            programador.sincronizarAhora()
            Result.success(id)
        } catch (e: ErrorDeProgreso) {
            Result.failure(e)
        } catch (_: GeneralSecurityException) {
            // Sin cifrado no se guarda en claro: la transacción se revirtió (D-74).
            Result.failure(ErrorDeProgreso.NoSePudoGuardar())
        }
    }

    override suspend fun borrarPeso(fecha: LocalDate): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        val fechaIso = fecha.toString()
        if (pesoDao.delDia(alumnoId, fechaIso) == null) return@withContext Result.failure(ErrorDeProgreso.NoEncontrado())
        // El backend puede tener un valor anterior de ese día aunque el de acá esté sin enviar: siempre va a la red.
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeProgreso.SinConexion())
        enLinea {
            procesador.conLaColaQuieta {
                exigirSesion(alumnoId)
                val visto = pesoDao.delDia(alumnoId, fechaIso)?.id ?: throw ErrorDeProgreso.NoEncontrado()
                exigirBorrado(api.borrarPeso(fechaIso))
                transaccion {
                    exigirSesion(alumnoId)
                    // Si mientras volvía el DELETE el alumno registró otro peso ese día, ese queda con su envío:
                    // lo cargó después de pedir el borrado (D-136).
                    if (pesoDao.delDia(alumnoId, fechaIso)?.id == visto) {
                        cola.retirar(alumnoId, OperacionDeProgreso.TIPO_PESO_REGISTRADO, visto)
                        pesoDao.borrarDelDia(alumnoId, fechaIso)
                    }
                }
            }
        }
    }

    override suspend fun guardarFoto(fecha: LocalDate, uri: String): Result<String> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        val ahora = ahora()
        validarFechaDeFoto(fecha, hoyLocal(ahora))?.let { return@withContext Result.failure(it) }
        // Solo lo que entrega un proveedor de contenido (selector de fotos, MediaStore o FileProvider): un
        // `file://` podría apuntar a archivos privados de la app (D-137).
        if (!esUriDeContenido(uri)) return@withContext Result.failure(ErrorDeProgreso.OrigenNoPermitido())
        if (fotoDao.contar(alumnoId) >= LimitesProgreso.FOTOS_MAX) return@withContext Result.failure(ErrorDeProgreso.LimiteDeFotos())
        val jpeg = when (val preparada = compresor.preparar(uri)) {
            is FotoPreparada.Lista -> preparada.jpeg
            FotoPreparada.Ilegible -> return@withContext Result.failure(ErrorDeProgreso.ImagenIlegible())
            FotoPreparada.DemasiadoGrande -> return@withContext Result.failure(ErrorDeProgreso.FotoDemasiadoGrande())
        }
        val id = UUID.randomUUID().toString()
        val fechaIso = fecha.toString()
        var guardada = false
        try {
            // El archivo va antes que la fila: la cola nunca ve una foto sin su JPEG. Si algo falla, se borra.
            archivos.withLock { guardarArchivoYFila(alumnoId, id, fechaIso, ahora, jpeg) }
            guardada = true
            programador.sincronizarAhora()
            Result.success(id)
        } catch (e: ErrorDeProgreso) {
            Result.failure(e)
        } catch (_: GeneralSecurityException) {
            Result.failure(ErrorDeProgreso.NoSePudoGuardar())
        } catch (_: IOException) {
            Result.failure(ErrorDeProgreso.NoSePudoGuardar())
        } finally {
            if (!guardada) almacen.borrar(id)
        }
    }

    /** Escribe el JPEG y, en una transacción que vuelve a leer la sesión, encola la foto y la guarda en Room. */
    private suspend fun guardarArchivoYFila(alumnoId: String, id: String, fechaIso: String, ahora: Instant, jpeg: ByteArray) {
        val bytes = almacen.guardar(id, jpeg)
        transaccion {
            exigirSesion(alumnoId)
            if (fotoDao.contar(alumnoId) >= LimitesProgreso.FOTOS_MAX) throw ErrorDeProgreso.LimiteDeFotos()
            cola.encolar(
                OutboxEntity.nueva(
                    alumnoId = alumnoId,
                    tipoOperacion = OperacionDeProgreso.TIPO_FOTO_SUBIDA,
                    entidad = OperacionDeProgreso.ENTIDAD_FOTO,
                    entidadId = id,
                    payload = json.encodeToString(FotoSubidaPayload(id, fechaIso)),
                    creadoEn = ahora,
                ),
            )
            fotoDao.insertar(listOf(FotoProgresoEntity(id, alumnoId, fechaIso, ahora.toEpochMilli(), bytes)))
        }
    }

    override suspend fun borrarFoto(id: String): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        if (fotoDao.foto(id, alumnoId) == null) return@withContext Result.failure(ErrorDeProgreso.NoEncontrado())
        // Siempre va al backend, aunque la fila parezca no enviada: una subida cortada a mitad puede haber
        // llegado y la foto quedaría en el servidor (D-132).
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeProgreso.SinConexion())
        enLinea {
            procesador.conLaColaQuieta {
                exigirSesion(alumnoId)
                exigirBorrado(api.borrarFoto(id))
                transaccion {
                    exigirSesion(alumnoId)
                    cola.retirar(alumnoId, OperacionDeProgreso.TIPO_FOTO_SUBIDA, id)
                    fotoDao.borrar(alumnoId, listOf(id))
                }
                almacen.borrar(id)
            }
        }
    }

    override suspend fun refrescar(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        val hoy = hoyLocal(ahora())
        val desde = hoy.minusDays(LimitesProgreso.DIAS_DE_HISTORIAL).toString()
        // Un día más: el backend fecha en UTC, que puede ir adelantado.
        val hasta = hoy.plusDays(1).toString()
        enLinea {
            procesador.conLaColaQuieta {
                val pesos = api.pesos(desde, hasta).map { it.toEntity(alumnoId) }
                val fotos = api.fotos().map { it.toEntity(alumnoId) }
                transaccion {
                    exigirSesion(alumnoId)
                    reemplazarPesos(alumnoId, desde, hasta, pesos)
                    reemplazarFotos(alumnoId, fotos)
                }
                // Los archivos de las fotos que se fueron y cualquier huérfano, de todas las cuentas (el directorio
                // es uno solo), sin cruzarse con una foto que se está guardando (D-135).
                archivos.withLock { almacen.conservarSolo(fotoDao.todosLosIds()) }
            }
        }
    }

    /** Los pesos del rango quedan como en el backend, salvo los días que tienen un peso con fila en la cola. */
    private suspend fun reemplazarPesos(alumnoId: String, desde: String, hasta: String, remotos: List<RegistroPesoEntity>) {
        pesoDao.borrarEnviadosDelRango(alumnoId, desde, hasta)
        val conPesoLocal = pesoDao.fechas(alumnoId).toSet()
        pesoDao.insertar(remotos.filter { it.fecha !in conPesoLocal })
    }

    /**
     * Las fotos subidas quedan como en el backend: se borran las que ya no están (por ejemplo, borradas desde
     * otro celular) y se suman las nuevas, sin archivo. Las que tienen fila en la cola no se tocan. Sus
     * archivos los borra el barrido de [refrescar], después de la transacción.
     */
    private suspend fun reemplazarFotos(alumnoId: String, remotas: List<FotoProgresoEntity>) {
        val idsRemotos = remotas.map { it.id }.toSet()
        val quitadas = fotoDao.subidas(alumnoId).map { it.id }.filterNot { it in idsRemotos }
        if (quitadas.isNotEmpty()) fotoDao.borrar(alumnoId, quitadas)
        val locales = fotoDao.ids(alumnoId).toSet()
        fotoDao.insertar(remotas.filterNot { it.id in locales })
    }

    override suspend fun descargarFoto(id: String): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeProgreso.SinSesion())
        val foto = fotoDao.foto(id, alumnoId) ?: return@withContext Result.failure(ErrorDeProgreso.NoEncontrado())
        // Con la fila anotada pero sin el archivo (se borró por fuera de la app), se vuelve a bajar.
        if (foto.bytesLocal != null && almacen.archivo(id).isFile) return@withContext Result.success(Unit)
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeProgreso.SinConexion())
        enLinea {
            val respuesta = api.archivoDeFoto(id)
            if (!respuesta.isSuccessful) {
                val sinConsentimiento = respuesta.exigeConsentimiento()
                throw when {
                    respuesta.code() == NO_ENCONTRADO -> ErrorDeProgreso.NoEncontrado()
                    sinConsentimiento -> ErrorDeProgreso.SinConsentimiento()
                    else -> ErrorDeProgreso.Inesperado()
                }
            }
            val cuerpo = respuesta.body() ?: throw ErrorDeProgreso.Inesperado()
            val bytes = cuerpo.use {
                // Solo un JPEG se guarda como foto (D-138); el backend siempre responde image/jpeg (D-120).
                val tipo = it.contentType()
                if (tipo?.type != "image" || tipo.subtype != "jpeg") throw ErrorDeProgreso.Inesperado()
                try {
                    almacen.guardar(id, it.byteStream(), LimitesProgreso.FOTO_BYTES_MAX)
                } catch (_: ArchivoDemasiadoGrande) {
                    throw ErrorDeProgreso.Inesperado()
                }
            }
            val anotada = transaccion { if (sesion.alumnoId() == alumnoId) fotoDao.anotarArchivo(id, alumnoId, bytes) else 0 }
            if (anotada == 0) {
                // La foto se borró o la sesión cambió mientras bajaba: el archivo no queda sin dueño.
                almacen.borrar(id)
                throw ErrorDeProgreso.NoEncontrado()
            }
        }
    }

    /**
     * Corre [bloque], que llama a la red, y traduce sus fallos (sin leer el cuerpo del error): sin red,
     * [ErrorDeProgreso.SinConexion]; un código no exitoso o una respuesta que no se puede interpretar o
     * guardar, [ErrorDeProgreso.Inesperado]. Una transacción que falló ya se revirtió.
     */
    private suspend fun enLinea(bloque: suspend () -> Unit): Result<Unit> = try {
        bloque()
        Result.success(Unit)
    } catch (e: ErrorDeProgreso) {
        Result.failure(e)
    } catch (_: IOException) {
        Result.failure(ErrorDeProgreso.SinConexion())
    } catch (e: HttpException) {
        // El `409` `CONSENTIMIENTO_REQUERIDO` no es un fallo del servidor: el alumno todavía no aceptó (D-146).
        val sinConsentimiento = e.code() == CONFLICTO && e.apiError(json)?.codigo == CODIGO_CONSENTIMIENTO_REQUERIDO
        Result.failure(if (sinConsentimiento) ErrorDeProgreso.SinConsentimiento() else ErrorDeProgreso.Inesperado())
    } catch (_: IllegalArgumentException) {
        // También `SerializationException`: una respuesta ilegible o un id que no es UUID.
        Result.failure(ErrorDeProgreso.Inesperado())
    } catch (_: DateTimeParseException) {
        Result.failure(ErrorDeProgreso.Inesperado())
    } catch (_: SQLiteConstraintException) {
        Result.failure(ErrorDeProgreso.Inesperado())
    }

    private suspend fun exigirSesion(alumnoId: String) {
        if (sesion.alumnoId() != alumnoId) throw ErrorDeProgreso.SinSesion()
    }

    /** Un borrado sale bien con `204` y también con `404`: ya no estaba, o un reintento de uno hecho (D-121). */
    private fun exigirBorrado(respuesta: Response<Unit>) {
        val codigo = respuesta.code()
        if (codigo in 200..299 || codigo == NO_ENCONTRADO) return
        throw if (respuesta.exigeConsentimiento()) ErrorDeProgreso.SinConsentimiento() else ErrorDeProgreso.Inesperado()
    }

    /** Si es un `409` `CONSENTIMIENTO_REQUERIDO`. Lee y cierra el cuerpo del error. */
    private fun Response<*>.exigeConsentimiento(): Boolean {
        val cuerpo = errorBody() ?: return false
        return try {
            cuerpo.use { code() == CONFLICTO && json.decodeFromString<ApiErrorDto>(it.string()).codigo == CODIGO_CONSENTIMIENTO_REQUERIDO }
        } catch (_: Exception) {
            // Un cuerpo que no es un `ApiError` (un proxy, HTML) es un error inesperado.
            false
        }
    }

    /** Sin las fracciones de milisegundo: así lo que se guarda y lo que se compara es lo mismo. */
    private fun ahora(): Instant = Instant.ofEpochMilli(reloj().toEpochMilli())

    private fun hoyLocal(ahora: Instant): LocalDate = ahora.atZone(ZoneId.systemDefault()).toLocalDate()

    private fun esUriDeContenido(uri: String): Boolean =
        uri.regionMatches(0, ESQUEMA_CONTENIDO, 0, ESQUEMA_CONTENIDO.length, ignoreCase = true)

    private companion object {
        const val NO_ENCONTRADO = 404
        const val CONFLICTO = 409
        const val CODIGO_CONSENTIMIENTO_REQUERIDO = "CONSENTIMIENTO_REQUERIDO"
        const val ESQUEMA_CONTENIDO = "content://"
    }
}
