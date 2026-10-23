package com.glasser.android.core.sync

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.apiError
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/** Qué tiene que hacer el worker después de una pasada por la cola. */
enum class ResultadoProceso {
    /** No quedan filas pendientes para la sesión actual (o no hay sesión de alumno). */
    TERMINADO,

    /** Una fila falló de forma reintentable y la cola se detuvo para respetar el orden. */
    REINTENTAR,
}

/** Cómo terminó el envío de una fila. */
internal sealed interface ResultadoEnvio {
    /** 2xx, o un error que el manejador reconoce como "ya aplicada". La fila se borra. */
    data object Enviada : ResultadoEnvio

    /** Error transitorio: la fila queda pendiente y la cola se detiene. */
    data class Reintentable(val motivo: String) : ResultadoEnvio

    /** El backend la rechazó: la fila pasa a ERROR y la cola sigue con la siguiente. */
    data class Rechazada(val motivo: String) : ResultadoEnvio
}

/**
 * Envía la cola de salida del alumno de la sesión actual, en orden FIFO (D-53).
 *
 * - Solo toma filas del alumnoId de la sesión: el cliente HTTP manda el token vigente, así que una
 *   fila de otra cuenta nunca sale con ese token. Antes de cada fila vuelve a leer la sesión y, si
 *   cambió (logout o login de otro), se detiene.
 * - Una fila reintentable detiene la cola: la siguiente puede ser hija de esa (una serie de un
 *   entrenamiento) y no puede llegar antes que su padre.
 * - Un rechazo (4xx no reintentable) marca la fila ERROR y sigue con el resto.
 * - Es idempotente: una fila se borra recién después del 2xx, así que si la respuesta se pierde se
 *   reenvía la misma fila, con el mismo `entidadId`, y el backend no duplica nada (D-10). Nunca se
 *   regeneran ids.
 *
 * Es `@Singleton` con un [Mutex]: el trabajo único y el periódico pueden coincidir, y así nunca
 * procesan la cola a la vez.
 */
@Singleton
class ProcesadorOutbox @Inject constructor(
    private val dao: OutboxDao,
    private val sesion: SesionActual,
    manejadores: Set<@JvmSuppressWildcards ManejadorDeOperacion>,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private val manejadoresPorTipo: Map<String, ManejadorDeOperacion> = manejadores.associateBy { it.tipoOperacion }
        .also { require(it.size == manejadores.size) { "Hay dos manejadores para el mismo tipoOperacion" } }

    private val mutex = Mutex()

    suspend fun procesar(): ResultadoProceso = withContext(io) {
        mutex.withLock { procesarCola() }
    }

    private suspend fun procesarCola(): ResultadoProceso {
        val alumnoId = sesion.alumnoId() ?: return ResultadoProceso.TERMINADO
        while (true) {
            if (sesion.alumnoId() != alumnoId) return ResultadoProceso.TERMINADO
            val fila = dao.primeraPendiente(alumnoId) ?: return ResultadoProceso.TERMINADO
            when (val resultado = enviar(fila)) {
                ResultadoEnvio.Enviada -> dao.borrar(fila.seq)
                is ResultadoEnvio.Rechazada -> dao.marcarError(fila.seq, resultado.motivo)
                is ResultadoEnvio.Reintentable -> {
                    dao.registrarFallo(fila.seq, resultado.motivo)
                    return ResultadoProceso.REINTENTAR
                }
            }
        }
    }

    private suspend fun enviar(fila: OutboxEntity): ResultadoEnvio {
        val manejador = manejadoresPorTipo[fila.tipoOperacion]
            ?: return ResultadoEnvio.Rechazada(MOTIVO_TIPO_DESCONOCIDO)
        return try {
            manejador.enviar(fila)
            ResultadoEnvio.Enviada
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            clasificarHttp(e.code(), e.apiError(json)?.codigo, manejador)
        } catch (_: IOException) {
            ResultadoEnvio.Reintentable(MOTIVO_SIN_CONEXION)
        } catch (_: SerializationException) {
            // Payload guardado que no se puede leer o respuesta 2xx ilegible: reintentar no lo arregla.
            ResultadoEnvio.Rechazada(MOTIVO_JSON_INVALIDO)
        } catch (e: Exception) {
            // Un bug local no puede trabar la cola para siempre: la fila queda en ERROR, visible.
            ResultadoEnvio.Rechazada("$MOTIVO_ERROR_LOCAL ${e::class.simpleName}")
        }
    }
}

/**
 * Clasificación de una respuesta no exitosa (D-53). El 401 llega acá solo si el refresh automático
 * ya falló: no es culpa de la fila, así que se reintenta y la cola espera el próximo login.
 */
internal fun clasificarHttp(codigoHttp: Int, codigoApi: String?, manejador: ManejadorDeOperacion): ResultadoEnvio {
    if (manejador.yaAplicada(codigoHttp, codigoApi)) return ResultadoEnvio.Enviada
    val motivo = if (codigoApi == null) "HTTP $codigoHttp" else "HTTP $codigoHttp $codigoApi"
    val reintentable = when {
        codigoHttp == 401 -> true
        codigoHttp == 408 || codigoHttp == 429 -> true
        codigoHttp == 409 -> codigoApi == CODIGO_CONFLICTO_CONCURRENCIA
        codigoHttp in 400..499 -> false
        else -> true // 5xx y cualquier otro código no exitoso
    }
    return if (reintentable) ResultadoEnvio.Reintentable(motivo) else ResultadoEnvio.Rechazada(motivo)
}

/** `409` que se reintenta: otro request tenía el lock del mismo recurso (D-38, D-44). */
internal const val CODIGO_CONFLICTO_CONCURRENCIA = "CONFLICTO_CONCURRENCIA"

internal const val MOTIVO_SIN_CONEXION = "SIN_CONEXION"
internal const val MOTIVO_TIPO_DESCONOCIDO = "TIPO_DESCONOCIDO"
internal const val MOTIVO_JSON_INVALIDO = "JSON_INVALIDO"
internal const val MOTIVO_ERROR_LOCAL = "ERROR_LOCAL"
