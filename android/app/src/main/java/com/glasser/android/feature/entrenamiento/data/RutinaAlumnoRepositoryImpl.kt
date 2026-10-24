package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
import com.glasser.android.feature.rutinas.data.RutinaDao
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntidades
import com.glasser.android.feature.rutinas.data.toDomain
import com.glasser.android.feature.rutinas.data.toEntidades
import com.glasser.android.feature.rutinas.domain.Rutina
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

/**
 * Rutina del alumno con Room como fuente de verdad (regla 1). Usa las mismas tablas que la caché del
 * coach (D-47) con `coachId` nulo (D-58), filtradas por el alumnoId de la sesión. Cada respuesta
 * reemplaza la copia entera en una transacción, porque los ids de días y ejercicios cambian en cada
 * versión (D-38). Los errores se traducen por código HTTP, sin leer el cuerpo.
 */
class RutinaAlumnoRepositoryImpl @Inject constructor(
    private val api: RutinaAlumnoApi,
    private val dao: RutinaDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    @IoDispatcher private val io: CoroutineDispatcher,
) : RutinaAlumnoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observar(): Flow<Rutina?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(null)
        else dao.observarPropia(alumnoId).map { it?.toDomain() }
    }

    override suspend fun sincronizar(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext fallo(ErrorDeRutinaAlumno.Inesperado())
        try {
            val respuesta = api.vigente()
            when {
                // 204: todavía no tiene rutina (D-40). No es un error.
                respuesta.code() == SIN_RUTINA -> escribirSiSigueLaSesion(alumnoId) { borrarCache(alumnoId) }
                respuesta.isSuccessful -> {
                    val cuerpo = respuesta.body() ?: throw SerializationException("Respuesta 2xx sin cuerpo")
                    val entidades = cuerpo.toEntidades(alumnoId, coachId = null)
                    escribirSiSigueLaSesion(alumnoId) { reemplazarCache(entidades) }
                }
                // 404: la cuenta no existe o está de baja (D-41). Lo cacheado deja de verse.
                respuesta.code() == NO_ENCONTRADO -> {
                    escribirSiSigueLaSesion(alumnoId) { borrarCache(alumnoId) }
                    fallo(ErrorDeRutinaAlumno.CuentaNoDisponible())
                }
                else -> fallo(ErrorDeRutinaAlumno.Inesperado())
            }
        } catch (_: IOException) {
            fallo(ErrorDeRutinaAlumno.SinConexion())
        } catch (_: SerializationException) {
            fallo(ErrorDeRutinaAlumno.Inesperado())
        } catch (_: DateTimeParseException) {
            fallo(ErrorDeRutinaAlumno.Inesperado())
        }
    }

    /**
     * Corre [escritura] en una transacción solo si la sesión sigue siendo de [alumnoId]. La verificación
     * va dentro de la transacción: si el logout borró la sesión mientras la respuesta estaba en vuelo,
     * no se vuelven a escribir datos del alumno anterior después de la limpieza (D-57).
     */
    private suspend fun escribirSiSigueLaSesion(alumnoId: String, escritura: suspend () -> Unit): Result<Unit> {
        val escrito = transaccion {
            if (sesion.alumnoId() != alumnoId) {
                false
            } else {
                escritura()
                true
            }
        }
        return if (escrito) Result.success(Unit) else fallo(ErrorDeRutinaAlumno.Inesperado())
    }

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

    private fun fallo(error: ErrorDeRutinaAlumno): Result<Unit> = Result.failure(error)

    private companion object {
        const val SIN_RUTINA = 204
        const val NO_ENCONTRADO = 404
    }
}
