package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * Las acciones online (alta, editar, pausar, reactivar, baja) escriben primero en la red y, solo si
 * tienen éxito, hacen upsert en Room: si la red falla, la copia local no se toca. Una respuesta que
 * llega después de que la sesión cambió (logout) no se escribe. Las lecturas salen de Room (CLAUDE.md,
 * regla 1).
 *
 * `aceptarConsentimiento` es la excepción offline (regla 2): escribe en Room (fila de la cola de salida
 * + marca en `consentimiento_local`) en una transacción y, al terminarla, programa el envío con
 * WorkManager. No llama a la red: la envía el `SyncWorker` (D-56). La marca local existe porque el
 * alumno no tiene fila propia en `alumno` (esa tabla es la copia del coach): ver D-63.
 *
 * Los errores se traducen por código HTTP sin leer el cuerpo: 404 -> NoEncontrado, 409 -> EmailEnUso,
 * IOException -> SinConexion, el resto -> Inesperado.
 */
class AlumnoRepositoryImpl @Inject constructor(
    private val api: AlumnoApi,
    private val transaccion: TransactionRunner,
    private val alumnoDao: AlumnoDao,
    private val consentimientoLocalDao: ConsentimientoLocalDao,
    private val cola: ColaDeSalida,
    private val programador: ProgramadorSync,
    private val sesion: SesionActual,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AlumnoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun alumnos(): Flow<List<Alumno>> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(emptyList())
        else alumnoDao.observarPorCoach(coachId).map { filas -> filas.map { it.toDomain() } }
    }

    /** Solo si es del coach de la sesión (D-65): un id de otro coach emite `null`, como si no existiera. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun alumno(id: String): Flow<Alumno?> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(null)
        else alumnoDao.observarPorId(id, coachId).map { it?.toDomain() }
    }

    override suspend fun sincronizar(): Result<Unit> = withContext(io) {
        val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        enRed {
            val remotos = api.listar().map { it.toEntity(coachId) }
            escribirSiSigueLaSesion(coachId) {
                alumnoDao.borrarPorCoach(coachId)
                alumnoDao.guardarTodos(remotos)
            }
        }
    }

    override suspend fun altaEInvitacion(
        nombre: String,
        email: String,
        restriccionesSalud: String?,
    ): Result<AltaAlumnoResult> = withContext(io) {
        val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        enRed {
            val respuesta = api.alta(AltaAlumnoRequestDto(nombre, email, restriccionesSalud))
            // El alta no devuelve fechas: el alumno recién creado está INVITADO y sin consentimiento.
            // Se arma la fila local con creadoEn = ahora; el valor exacto del backend llega en la
            // próxima sincronización.
            val entidad = respuesta.toEntityRecienCreado(coachId, creadoEn = reloj())
            escribirSiSigueLaSesion(coachId) { alumnoDao.guardar(entidad) }
            AltaAlumnoResult(entidad.toDomain(), respuesta.passwordProvisoria)
        }
    }

    override suspend fun editar(id: String, restriccionesSalud: String?): Result<Alumno> =
        accionQueDevuelveAlumno { api.editar(id, EditarAlumnoRequestDto(restriccionesSalud)) }

    override suspend fun pausar(id: String): Result<Alumno> =
        accionQueDevuelveAlumno { api.pausar(id) }

    override suspend fun reactivar(id: String): Result<Alumno> =
        accionQueDevuelveAlumno { api.reactivar(id) }

    override suspend fun baja(id: String): Result<Unit> = withContext(io) {
        val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        enRed {
            api.baja(id)
            // Baja lógica: el alumno pasa a BAJA en el backend. Se refresca la fila local.
            val entidad = api.detalle(id).toEntity(coachId)
            escribirSiSigueLaSesion(coachId) { alumnoDao.guardar(entidad) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun consentimientoAceptado(): Flow<Boolean> = sesion.alumnoId
        .distinctUntilChanged()
        .flatMapLatest { alumnoId ->
            if (alumnoId == null) flowOf(false) else consentimientoLocalDao.observarAceptado(alumnoId)
        }
        .distinctUntilChanged()

    override suspend fun aceptarConsentimiento(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId()
            ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        val ahora = reloj()
        // Regla 2: la escritura local no depende de la red. La fila de la cola y la marca local van en
        // la misma transacción; el payload es solo el cuerpo del request, sin datos del alumno, y se
        // guarda cifrado (D-74). Si el alumno ya había aceptado, la marca conserva la fecha de la
        // primera vez.
        try {
            transaccion {
                // Primero la cola: si el Keystore no puede cifrar, no se escribe nada.
                cola.encolar(
                    OutboxEntity.nueva(
                        alumnoId = alumnoId,
                        tipoOperacion = ManejadorConsentimiento.TIPO_CONSENTIMIENTO_ACEPTADO,
                        entidad = ManejadorConsentimiento.ENTIDAD_ALUMNO,
                        entidadId = alumnoId,
                        payload = json.encodeToString(ConsentimientoRequestDto(acepto = true)),
                        creadoEn = ahora,
                    ),
                )
                consentimientoLocalDao.insertarSiNoExiste(
                    ConsentimientoLocalEntity(alumnoId = alumnoId, aceptadoEnMillis = ahora.toEpochMilli()),
                )
            }
        } catch (_: GeneralSecurityException) {
            // Sin cifrado no se guarda en claro: la transacción se revirtió y la pantalla avisa (D-74).
            return@withContext fallo(ErrorDeAlumno.Inesperado())
        }
        // Al terminar la transacción, nunca dentro: si se revirtiera, no habría nada que enviar.
        programador.sincronizarAhora()
        Result.success(Unit)
    }

    private suspend fun accionQueDevuelveAlumno(accion: suspend () -> AlumnoDto): Result<Alumno> =
        withContext(io) {
            val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
            enRed {
                val entidad = accion().toEntity(coachId)
                escribirSiSigueLaSesion(coachId) { alumnoDao.guardar(entidad) }
                entidad.toDomain()
            }
        }

    private suspend fun coachIdActual(): String? = sesion.coachId()

    /**
     * Corre [escritura] en una transacción solo si la sesión sigue siendo del coach [coachId]; si no,
     * tira [SesionCambiada]. Cancelar las requests en el logout no alcanza: una respuesta que Retrofit ya
     * leyó se escribiría igual, y reinsertaría alumnos con sus restricciones de salud después de la
     * limpieza. La verificación va dentro de la transacción, que en Room es exclusiva, y la limpieza
     * corre después de borrar la sesión (D-57, D-65).
     */
    private suspend fun escribirSiSigueLaSesion(coachId: String, escritura: suspend () -> Unit) {
        val escrito = transaccion {
            if (sesion.coachId() != coachId) {
                false
            } else {
                escritura()
                true
            }
        }
        if (!escrito) throw SesionCambiada()
    }

    /**
     * Ejecuta [bloque] traduciendo los fallos de red a [ErrorDeAlumno]. Si la sesión cambió durante la
     * request no se escribió nada y el resultado es Inesperado: la pantalla que la pidió ya no está.
     */
    private suspend fun <T> enRed(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (_: SesionCambiada) {
        Result.failure(ErrorDeAlumno.Inesperado())
    } catch (e: HttpException) {
        Result.failure(
            when (e.code()) {
                404 -> ErrorDeAlumno.NoEncontrado()
                409 -> ErrorDeAlumno.EmailEnUso()
                else -> ErrorDeAlumno.Inesperado()
            },
        )
    } catch (_: IOException) {
        Result.failure(ErrorDeAlumno.SinConexion())
    } catch (_: SerializationException) {
        Result.failure(ErrorDeAlumno.Inesperado())
    }

    private fun <T> fallo(error: ErrorDeAlumno): Result<T> = Result.failure(error)

    /** La sesión ya no es la del coach que hizo la request: no se escribe nada. */
    private class SesionCambiada : Exception()
}
