package com.glasser.android.feature.engagement.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.AlertasDeAlumno
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.Tablero
import com.glasser.android.feature.engagement.domain.lunesDe
import com.glasser.android.feature.progreso.data.uuidCanonico
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Tablero, alertas y resúmenes de los alumnos del coach (D-165 a D-167).
 *
 * - Lecturas: flujos de Room con el coachId de la sesión. El tablero y cada lista de alertas se leen en una
 *   sola consulta con su marca de descarga, así "nunca se bajó" se distingue de "vacío".
 * - `refrescar*` reemplazan la copia local en una transacción que vuelve a leer la sesión. Un `404` de un
 *   alumno, o que deje de venir en el tablero, borra sus alertas y resúmenes cacheados: el coach ya no tiene
 *   acceso (regla 3). El resumen solo se lee de un alumno del tablero cacheado (D-171).
 * - [marcarVista] es una llamada en línea, sin cola (la outbox es de los registros del alumno): sin red falla
 *   al instante y Room solo cambia si el backend respondió `200`.
 * - Un alumnoId o un alertaId que no es UUID no llega a la URL: es [ErrorDeEngagement.NoEncontrado].
 */
class EngagementCoachRepositoryImpl @Inject constructor(
    private val api: EngagementApi,
    private val tableroDao: TableroDao,
    private val resumenDao: ResumenSemanalDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    private val conectividad: Conectividad,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : EngagementCoachRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarTablero(): Flow<Tablero?> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(null) else tableroDao.observarTablero(coachId).map { it?.toDomain() }.flowOn(io)
    }

    override suspend fun refrescarTablero(): Result<Unit> = withContext(io) {
        val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        enLinea(json) {
            val tablero = api.tablero().toTableroDescargado(coachId)
            val marca = TableroCoachEntity(coachId, reloj().toEpochMilli())
            escribirSiSigueLaSesion(coachId) {
                // Un alumno que ya no viene (pausado, reasignado o sin consentimiento) no sigue a la vista sin red.
                val presentes = tablero.filas.map { it.alumnoId }.toSet()
                (tableroDao.alumnosConCache(coachId) + resumenDao.alumnos()).toSet()
                    .minus(presentes)
                    .forEach { borrarCacheDelAlumno(coachId, it) }
                tableroDao.borrarAlertasDelTablero(coachId)
                tableroDao.borrarFilasDelTablero(coachId)
                tableroDao.insertarFilasDelTablero(tablero.filas)
                tableroDao.insertarAlertasDelTablero(tablero.alertas)
                tableroDao.guardarMarcaDelTablero(marca)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarAlertas(alumnoId: String): Flow<AlertasDeAlumno?> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(null) else tableroDao.observarAlertas(coachId, alumnoId).map { it?.toDomain() }.flowOn(io)
    }

    override suspend fun refrescarAlertas(alumnoId: String): Result<Unit> = withContext(io) {
        val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        val id = uuidONull(alumnoId) ?: return@withContext Result.failure(ErrorDeEngagement.NoEncontrado())
        conAccesoAlAlumno(coachId, id) {
            val alertas = api.alertas(id).toAlertasDeAlumno(coachId, id)
            val marca = AlertasDescargadasEntity(coachId, id, reloj().toEpochMilli())
            escribirSiSigueLaSesion(coachId) {
                tableroDao.borrarAlertas(coachId, id)
                tableroDao.insertarAlertas(alertas)
                tableroDao.guardarMarcaDeAlertas(marca)
            }
        }
    }

    override suspend fun marcarVista(alumnoId: String, alertaId: String): Result<Alerta> = withContext(io) {
        val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        val alumno = uuidONull(alumnoId) ?: return@withContext Result.failure(ErrorDeEngagement.NoEncontrado())
        val alerta = uuidONull(alertaId) ?: return@withContext Result.failure(ErrorDeEngagement.NoEncontrado())
        // Se avisa al instante, sin esperar un timeout, y sin tocar Room (engagement.md 6.4).
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeEngagement.SinConexion())
        enLinea(json) {
            val respuesta = api.marcarVista(alumno, alerta)
            val vista = respuesta.toDomain(alumno)
            require(vista.id == alerta) { "El backend respondió otra alerta" }
            escribirSiSigueLaSesion(coachId) {
                tableroDao.anotarVista(coachId, alumno, alerta, vista.estado.name, vista.vistaEn?.toEpochMilli())
                // Ya no está abierta: sale del tablero aunque el tablero no se vuelva a bajar.
                tableroDao.quitarAlertaDelTablero(coachId, alerta)
            }
            vista
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarResumen(alumnoId: String, semana: LocalDate): Flow<ResumenSemanal?> =
        sesion.coachId.flatMapLatest { coachId ->
            val id = uuidONull(alumnoId)
            if (coachId == null || id == null) {
                flowOf(null)
            } else {
                // Solo de un alumno del tablero cacheado de este coach: la tabla no lleva coachId (D-171).
                resumenDao.observarDelTablero(coachId, id, lunesDe(semana).toString()).map { it?.toDomain() }.flowOn(io)
            }
        }

    override suspend fun refrescarResumen(alumnoId: String, semana: LocalDate?): Result<DescargaDeResumen> =
        withContext(io) {
            val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
            val id = uuidONull(alumnoId) ?: return@withContext Result.failure(ErrorDeEngagement.NoEncontrado())
            val lunes = semana?.let(::lunesDe)
            conAccesoAlAlumno(coachId, id) {
                val respuesta = api.resumenDeAlumno(id, lunes?.toString()).resumenOSinContenido()
                guardarResumenDescargado(resumenDao, id, lunes, respuesta?.toEntity(id, reloj())) { escritura ->
                    escribirSiSigueLaSesion(coachId, escritura)
                }
            }
        }

    /**
     * Corre [bloque] con [enLinea] y, si el backend respondió `404` por el alumno, borra lo que había de él en
     * Room: un alumno ajeno, pausado o dado de baja no sigue a la vista del coach sin red.
     */
    private suspend fun <T> conAccesoAlAlumno(coachId: String, alumnoId: String, bloque: suspend () -> T): Result<T> {
        val resultado = enLinea(json, bloque)
        if (resultado.exceptionOrNull() is ErrorDeEngagement.NoEncontrado) {
            transaccion {
                if (sesion.coachId() == coachId) borrarCacheDelAlumno(coachId, alumnoId)
            }
        }
        return resultado
    }

    /** Las alertas, su marca y los resúmenes cacheados de [alumnoId]. Corre dentro de una transacción. */
    private suspend fun borrarCacheDelAlumno(coachId: String, alumnoId: String) {
        tableroDao.borrarAlertas(coachId, alumnoId)
        tableroDao.borrarMarcaDeAlertas(coachId, alumnoId)
        resumenDao.borrarDelAlumno(alumnoId)
    }

    private suspend fun escribirSiSigueLaSesion(coachId: String, escritura: suspend () -> Unit) {
        val escrito = transaccion {
            if (sesion.coachId() == coachId) {
                escritura()
                true
            } else {
                false
            }
        }
        if (!escrito) throw ErrorDeEngagement.SinSesion()
    }

    private fun uuidONull(id: String): String? = try {
        uuidCanonico(id)
    } catch (_: IllegalArgumentException) {
        null
    }
}
