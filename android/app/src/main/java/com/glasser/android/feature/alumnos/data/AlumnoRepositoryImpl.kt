package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/**
 * Las acciones online (alta, editar, pausar, reactivar, baja) escriben primero en la red y, solo si
 * tienen éxito, hacen upsert en Room: si la red falla, la copia local no se toca. Las lecturas salen
 * de Room (CLAUDE.md, regla 1).
 *
 * `aceptarConsentimiento` es la excepción offline (regla 2): escribe en Room (outbox + alumno) en una
 * transacción y recién después intenta la red; si la red falla, la escritura local ya quedó hecha.
 *
 * Los errores se traducen por código HTTP sin leer el cuerpo: 404 -> NoEncontrado, 409 -> EmailEnUso,
 * IOException -> SinConexion, el resto -> Inesperado.
 */
class AlumnoRepositoryImpl @Inject constructor(
    private val api: AlumnoApi,
    private val transaccion: TransactionRunner,
    private val alumnoDao: AlumnoDao,
    private val outboxDao: ConsentimientoOutboxDao,
    private val sesion: SesionActual,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AlumnoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun alumnos(): Flow<List<Alumno>> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(emptyList())
        else alumnoDao.observarPorCoach(coachId).map { filas -> filas.map { it.toDomain() } }
    }

    override fun alumno(id: String): Flow<Alumno?> =
        alumnoDao.observarPorId(id).map { it?.toDomain() }

    override suspend fun sincronizar(): Result<Unit> = withContext(io) {
        val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        enRed {
            val remotos = api.listar().map { it.toEntity(coachId) }
            transaccion {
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
            alumnoDao.guardar(entidad)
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
            alumnoDao.guardar(api.detalle(id).toEntity(coachId))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun alumnoActual(): Flow<Alumno?> = sesion.coachId.flatMapLatest {
        // coachId se usa solo para determinar si hay sesión activa; el alumnoId se lee de forma
        // puntual en la corrutina que lo necesita. Para el Flow, observamos por el alumnoId de sesión.
        // Como SesionActual no expone un Flow<alumnoId>, accedemos al DAO directamente tras leer
        // el alumnoId de forma puntual. Se usa flatMapLatest sobre coachId como señal de cambio de
        // sesión (si el coach cambia, la sesión ya no es de alumno).
        // Decisión: la pantalla de consentimiento es del alumno, así que se llama desde contexto
        // donde coachId es null. Emitir null en ese caso no bloquea la pantalla; el ViewModel
        // maneja la condición con alumnoActual().
        kotlinx.coroutines.flow.flow {
            val alumnoId = sesion.alumnoId()
            if (alumnoId == null) {
                emit(null)
            } else {
                alumnoDao.observarPorId(alumnoId).collect { emit(it?.toDomain()) }
            }
        }
    }

    override suspend fun aceptarConsentimiento(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId()
            ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
        val ahora = reloj()
        // Regla 2: la escritura local no depende de la red. Se hace en una transacción y se sincroniza
        // después; si la red falla, la fila de outbox queda para que WorkManager la envíe (parte 10).
        transaccion {
            outboxDao.insertar(
                ConsentimientoOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    alumnoId = alumnoId,
                    creadoEnMillis = ahora.toEpochMilli(),
                ),
            )
            alumnoDao.obtenerPorId(alumnoId)?.let { actual ->
                if (actual.consentimientoEnMillis == null) {
                    alumnoDao.guardar(actual.copy(consentimientoEnMillis = ahora.toEpochMilli()))
                }
            }
        }
        enRed {
            api.aceptarConsentimiento(ConsentimientoRequestDto(acepto = true))
            Unit
        }
    }

    private suspend fun accionQueDevuelveAlumno(accion: suspend () -> AlumnoDto): Result<Alumno> =
        withContext(io) {
            val coachId = coachIdActual() ?: return@withContext fallo(ErrorDeAlumno.Inesperado())
            enRed {
                val entidad = accion().toEntity(coachId)
                alumnoDao.guardar(entidad)
                entidad.toDomain()
            }
        }

    private suspend fun coachIdActual(): String? = sesion.coachId()

    /** Ejecuta [bloque] traduciendo los fallos de red a [ErrorDeAlumno]. */
    private suspend fun <T> enRed(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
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
}
