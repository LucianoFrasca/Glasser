package com.glasser.android.feature.rutinas.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.apiError
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.ErrorDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import com.glasser.android.feature.rutinas.domain.RutinaRepository
import java.io.IOException
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * Rutina vigente con Room como fuente de verdad (CLAUDE.md, regla 1). Las acciones del coach van
 * primero a la red y solo tocan Room si la red responde OK (D-29); cada respuesta reemplaza en una
 * transacción todo lo cacheado de ese alumno, porque los ids de días y ejercicios cambian en cada
 * versión (D-38, D-47). Las lecturas filtran por el coach de la sesión.
 */
class RutinaRepositoryImpl @Inject constructor(
    private val api: RutinaApi,
    private val dao: RutinaDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
) : RutinaRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun rutinaVigente(alumnoId: String): Flow<Rutina?> = sesion.coachId.flatMapLatest { coachId ->
        if (coachId == null) flowOf(null)
        else dao.observar(alumnoId, coachId).map { it?.toDomain() }
    }

    override suspend fun cargar(alumnoId: String): Result<Unit> = withContext(io) {
        val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeRutina.Inesperado())
        enRed(alumnoId, coachId) {
            val respuesta = api.vigente(alumnoId)
            when {
                // 204: el alumno es del coach y todavía no tiene rutina (D-40). No es un error.
                respuesta.code() == SIN_RUTINA -> escribirSiSigueLaSesion(coachId) { borrarCache(alumnoId) }
                respuesta.isSuccessful -> {
                    val cuerpo = respuesta.body() ?: throw SerializationException("Respuesta 2xx sin cuerpo")
                    val entidades = cuerpo.toEntidades(alumnoId, coachId)
                    escribirSiSigueLaSesion(coachId) { reemplazarCache(entidades) }
                }
                else -> throw HttpException(respuesta)
            }
        }
    }

    override suspend fun guardar(alumnoId: String, borrador: BorradorRutina): Result<Rutina> = withContext(io) {
        val coachId = sesion.coachId() ?: return@withContext Result.failure(ErrorDeRutina.Inesperado())
        enRed(alumnoId, coachId) {
            val entidades = api.guardar(alumnoId, borrador.toRequestDto()).toEntidades(alumnoId, coachId)
            escribirSiSigueLaSesion(coachId) { reemplazarCache(entidades) }
            entidades.toDomain()
        }
    }

    /**
     * Corre [escritura] en una transacción solo si la sesión sigue siendo del coach [coachId]; si no,
     * tira [SesionCambiada]. Cancelar las requests en el logout no alcanza: una respuesta que Retrofit ya
     * leyó se escribiría igual después de la limpieza. La verificación va dentro de la transacción, que en
     * Room es exclusiva, y la limpieza corre después de borrar la sesión (D-57, D-65).
     */
    private suspend fun escribirSiSigueLaSesion(coachId: String, escritura: suspend () -> Unit) {
        if (!transaccion { siSigueLaSesion(coachId, escritura) }) throw SesionCambiada()
    }

    /** Se llama siempre dentro de una transacción. @return `true` si escribió. */
    private suspend fun siSigueLaSesion(coachId: String, escritura: suspend () -> Unit): Boolean {
        if (sesion.coachId() != coachId) return false
        escritura()
        return true
    }

    /** Se llama siempre dentro de una transacción. */
    private suspend fun reemplazarCache(entidades: RutinaVigenteEntidades) {
        borrarCache(entidades.rutina.alumnoId)
        dao.insertarRutina(entidades.rutina)
        dao.insertarDias(entidades.dias)
        dao.insertarEjercicios(entidades.ejercicios)
    }

    /** Hijos antes que padres, por las claves foráneas. Se llama siempre dentro de una transacción. */
    private suspend fun borrarCache(alumnoId: String) {
        dao.borrarEjercicios(alumnoId)
        dao.borrarDias(alumnoId)
        dao.borrarRutina(alumnoId)
    }

    /**
     * Ejecuta [bloque] traduciendo los fallos a [ErrorDeRutina]. Un `404` además borra lo cacheado de
     * ese alumno, si la sesión sigue siendo de [coachId]: ya no es accesible (ajeno o de baja, D-41) y no
     * tiene que seguir viéndose offline. Si la sesión cambió durante la request no se escribió nada y el
     * resultado es Inesperado: la pantalla que la pidió ya no está.
     */
    private suspend fun <T> enRed(alumnoId: String, coachId: String, bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (_: SesionCambiada) {
        Result.failure(ErrorDeRutina.Inesperado())
    } catch (e: HttpException) {
        if (e.code() == NO_ENCONTRADO) transaccion { siSigueLaSesion(coachId) { borrarCache(alumnoId) } }
        Result.failure(errorDeRutina(e.code(), if (e.code() == VALIDACION) e.apiError(json) else null))
    } catch (_: IOException) {
        Result.failure(ErrorDeRutina.SinConexion())
    } catch (_: SerializationException) {
        Result.failure(ErrorDeRutina.Inesperado())
    } catch (_: DateTimeParseException) {
        Result.failure(ErrorDeRutina.Inesperado())
    }

    /** La sesión ya no es la del coach que hizo la request: no se escribe nada. */
    private class SesionCambiada : Exception()

    private companion object {
        const val SIN_RUTINA = 204
        const val VALIDACION = 400
        const val NO_ENCONTRADO = 404
    }
}
