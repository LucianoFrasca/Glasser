package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDePlanAlimentacion
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionAlumnoRepository
import com.glasser.android.feature.nutricion.domain.PlanDelDia
import android.database.sqlite.SQLiteConstraintException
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
 * Plan de alimentación del alumno con Room como fuente de verdad (regla 1), filtrado por el alumnoId de
 * la sesión. Cada respuesta reemplaza la copia entera en una transacción, porque una versión nueva trae
 * ids nuevos de día, comida y alimento (D-71, D-102). Se descarga con el mismo disparador que la rutina
 * (la pantalla llama a [sincronizar]). Los errores se traducen por código HTTP, sin leer el cuerpo.
 */
class PlanAlimentacionAlumnoRepositoryImpl @Inject constructor(
    private val api: PlanAlimentacionAlumnoApi,
    private val dao: PlanAlimentacionDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PlanAlimentacionAlumnoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarDia(diaSemana: DiaDeLaSemana): Flow<PlanDelDia?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(null)
        else dao.observar(alumnoId).map { it?.toPlanDelDia(diaSemana) }
    }

    override suspend fun sincronizar(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext fallo(ErrorDePlanAlimentacion.Inesperado())
        try {
            val respuesta = api.vigente()
            when {
                // 204: todavía no tiene plan. No es un error.
                respuesta.code() == SIN_PLAN -> escribirSiSigueLaSesion(alumnoId) { borrarCopia(alumnoId) }
                respuesta.isSuccessful -> {
                    val cuerpo = respuesta.body() ?: throw SerializationException("Respuesta 2xx sin cuerpo")
                    val entidades = cuerpo.toEntidades(alumnoId)
                    escribirSiSigueLaSesion(alumnoId) { reemplazarCopia(entidades) }
                }
                // 404: la cuenta no existe o está de baja (D-71). Lo guardado deja de verse.
                respuesta.code() == NO_ENCONTRADO -> {
                    escribirSiSigueLaSesion(alumnoId) { borrarCopia(alumnoId) }
                    fallo(ErrorDePlanAlimentacion.CuentaNoDisponible())
                }
                else -> fallo(ErrorDePlanAlimentacion.Inesperado())
            }
        } catch (_: IOException) {
            fallo(ErrorDePlanAlimentacion.SinConexion())
        } catch (_: SerializationException) {
            fallo(ErrorDePlanAlimentacion.Inesperado())
        } catch (_: DateTimeParseException) {
            fallo(ErrorDePlanAlimentacion.Inesperado())
        } catch (_: SQLiteConstraintException) {
            // Un plan con ids repetidos o una comida sin su día: la transacción se revirtió y queda la copia anterior.
            fallo(ErrorDePlanAlimentacion.Inesperado())
        }
    }

    /**
     * Corre [escritura] en una transacción solo si la sesión sigue siendo de [alumnoId]: si el logout la
     * borró con la respuesta en vuelo, no se escriben datos del alumno anterior después de la limpieza (D-57).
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
        return if (escrito) Result.success(Unit) else fallo(ErrorDePlanAlimentacion.Inesperado())
    }

    private suspend fun reemplazarCopia(entidades: PlanAlimentacionEntidades) {
        borrarCopia(entidades.plan.alumnoId)
        dao.insertarPlan(entidades.plan)
        dao.insertarDias(entidades.dias)
        dao.insertarComidas(entidades.comidas)
        dao.insertarAlimentos(entidades.alimentos)
    }

    /** Hijos antes que padres, por las claves foráneas. Se llama siempre dentro de una transacción. */
    private suspend fun borrarCopia(alumnoId: String) {
        dao.borrarAlimentos(alumnoId)
        dao.borrarComidas(alumnoId)
        dao.borrarDias(alumnoId)
        dao.borrarPlan(alumnoId)
    }

    private fun fallo(error: ErrorDePlanAlimentacion): Result<Unit> = Result.failure(error)

    private companion object {
        const val SIN_PLAN = 204
        const val NO_ENCONTRADO = 404
    }
}
