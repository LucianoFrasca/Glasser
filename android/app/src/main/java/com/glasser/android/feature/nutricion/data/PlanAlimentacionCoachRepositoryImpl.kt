package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.apiError
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.feature.nutricion.domain.PaginaDeAlimentos
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoach
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import java.io.IOException
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * Plan de alimentación del coach, en línea (spec 0.2): no escribe en Room ni encola nada, así que no hay copia
 * local que limpiar en el logout. Sin red informada falla al instante ([Conectividad]) y sin coach en la sesión no
 * llama a la red. La búsqueda de alimentos usa la misma [AlimentoApi] del alumno; no guarda lo que trae, porque el
 * catálogo local de Room es por alumno.
 */
class PlanAlimentacionCoachRepositoryImpl @Inject constructor(
    private val api: PlanAlimentacionCoachApi,
    private val alimentoApi: AlimentoApi,
    private val sesion: SesionActual,
    private val conectividad: Conectividad,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PlanAlimentacionCoachRepository {

    override suspend fun vigente(alumnoId: String): Result<PlanAlimentacionCoach?> = enRed(enviado = null) {
        val respuesta = api.vigente(alumnoId)
        when {
            // 204: el alumno es del coach y todavía no tiene plan. No es un error.
            respuesta.code() == SIN_PLAN -> null
            respuesta.isSuccessful -> (respuesta.body() ?: throw SerializationException("Respuesta 2xx sin cuerpo")).toPlanCoach()
            else -> throw HttpException(respuesta)
        }
    }

    override suspend fun guardar(alumnoId: String, borrador: BorradorPlan): Result<PlanAlimentacionCoach> =
        enRed(enviado = borrador) { api.guardar(alumnoId, borrador.toRequestDto()).toPlanCoach() }

    override suspend fun buscarAlimentos(texto: String, pagina: Int): Result<PaginaDeAlimentos> = withContext(io) {
        val textoLimpio = texto.trim()
        if (textoLimpio.length > TEXTO_MAX || pagina !in 0..PAGINA_MAX) {
            return@withContext Result.failure(ErrorDeAlimento.BusquedaInvalida())
        }
        if (sesion.coachId() == null) return@withContext Result.failure(ErrorDeAlimento.Inesperado())
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeAlimento.SinConexion())
        try {
            val respuesta = alimentoApi.buscar(textoLimpio, pagina)
            Result.success(
                PaginaDeAlimentos(
                    alimentos = respuesta.contenido.map { it.toDomain() },
                    pagina = respuesta.pagina,
                    hayMas = respuesta.pagina + 1 < respuesta.totalPaginas,
                ),
            )
        } catch (_: IOException) {
            Result.failure(ErrorDeAlimento.SinConexion())
        } catch (_: HttpException) {
            Result.failure(ErrorDeAlimento.Inesperado())
        } catch (_: SerializationException) {
            Result.failure(ErrorDeAlimento.Inesperado())
        }
    }

    /**
     * Corre [bloque] en el dispatcher de IO, si hay coach en la sesión y red, y traduce sus fallos a
     * [ErrorDePlanCoach]. [enviado] es el borrador del guardado, para ubicar los detalles de un `400`.
     */
    private suspend fun <T> enRed(enviado: BorradorPlan?, bloque: suspend () -> T): Result<T> = withContext(io) {
        if (sesion.coachId() == null) return@withContext Result.failure(ErrorDePlanCoach.Inesperado())
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDePlanCoach.SinConexion())
        try {
            Result.success(bloque())
        } catch (e: HttpException) {
            Result.failure(errorDePlanCoach(e.code(), if (e.code() == SOLICITUD_INVALIDA) e.apiError(json) else null, enviado))
        } catch (_: IOException) {
            Result.failure(ErrorDePlanCoach.SinConexion())
        } catch (_: SerializationException) {
            Result.failure(ErrorDePlanCoach.Inesperado())
        } catch (_: DateTimeParseException) {
            Result.failure(ErrorDePlanCoach.Inesperado())
        }
    }

    private companion object {
        const val SIN_PLAN = 204
        const val SOLICITUD_INVALIDA = 400

        /** Cotas de `GET /api/alimentos` en el backend: texto de hasta 100 caracteres y página de 0 a 1000. */
        const val TEXTO_MAX = 100
        const val PAGINA_MAX = 1000
    }
}
