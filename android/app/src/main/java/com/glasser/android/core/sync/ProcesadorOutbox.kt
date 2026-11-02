package com.glasser.android.core.sync

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.apiError
import java.io.IOException
import java.time.Duration
import java.time.Instant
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
sealed interface ResultadoProceso {
    /** No quedan filas pendientes para la sesión actual (o no hay sesión de alumno). */
    data object Terminado : ResultadoProceso

    /** Una fila falló de forma reintentable y la cola se detuvo para respetar el orden. */
    data object Reintentar : ResultadoProceso

    /**
     * La fila de adelante está retenida para poder deshacerla (D-77) y se puede enviar desde [hasta]. No
     * se envió nada ni se tocó ninguna fila: las siguientes esperan detrás de ella (FIFO).
     */
    data class Esperar(val hasta: Instant) : ResultadoProceso
}

/** Cómo terminó el envío de una fila. */
internal sealed interface ResultadoEnvio {
    /** 2xx, o un error que el manejador reconoce como "ya aplicada". La fila se borra. */
    data object Enviada : ResultadoEnvio

    /**
     * Error transitorio: la fila queda pendiente y la cola se detiene. [cuentaParaTope] es `true`
     * solo para los 5xx: las esperas que no son culpa de la fila no la acercan al tope (D-75).
     */
    data class Reintentable(val motivo: String, val cuentaParaTope: Boolean) : ResultadoEnvio

    /** El backend la rechazó: la fila pasa a ERROR y la cola sigue con la siguiente. */
    data class Rechazada(val motivo: String) : ResultadoEnvio
}

/**
 * Envía la cola de salida del alumno de la sesión actual, en orden FIFO (D-55).
 *
 * - Solo toma filas del alumnoId de la sesión: el cliente HTTP manda el token vigente, así que una
 *   fila de otra cuenta nunca sale con ese token. Antes de cada fila vuelve a leer la sesión y, si
 *   cambió (logout o login de otro), se detiene.
 * - Descifra el payload ([CifradorDeCola], D-74) y se lo pasa en claro al [ManejadorDeOperacion]. Si
 *   no se puede descifrar nunca (dato alterado, otra clave), la fila pasa a ERROR (`PAYLOAD_ILEGIBLE`)
 *   y la cola sigue. Si el Keystore falló de forma pasajera, la cola espera sin descartar nada (D-80).
 * - Una fila reintentable detiene la cola: la siguiente puede ser hija de esa (una serie de un
 *   entrenamiento) y no puede llegar antes que su padre.
 * - Una fila retenida para deshacer ([estaRetenida], D-77) también la detiene, sin enviarse, sin
 *   sumar intentos y sin tocar las siguientes: la pasada termina con [ResultadoProceso.Esperar] y el
 *   worker programa la próxima para cuando sea elegible. La hora sale del [reloj] inyectado.
 * - Tope (D-75): una fila que recibe 5xx [MAX_INTENTOS_5XX] veces y tiene más de
 *   [ANTIGUEDAD_MINIMA_PARA_AGOTAR] pasa a ERROR (`REINTENTOS_AGOTADOS`), para que no trabe la cola
 *   para siempre.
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
    private val cifrador: CifradorDeCola,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private val manejadoresPorTipo: Map<String, ManejadorDeOperacion> = manejadores.associateBy { it.tipoOperacion }
        .also { require(it.size == manejadores.size) { "Hay dos manejadores para el mismo tipoOperacion" } }

    private val mutex = Mutex()

    suspend fun procesar(): ResultadoProceso = withContext(io) {
        mutex.withLock { procesarCola() }
    }

    /**
     * Corre [bloque] sin ninguna pasada de la cola en curso: espera a que termine la que esté corriendo y la
     * siguiente espera a [bloque]. Lo usan las operaciones en línea que no pueden cruzarse con un envío en
     * vuelo del mismo registro, como borrar un peso o una foto o refrescarlos (D-132, D-133). [bloque] no
     * puede llamar a [procesar].
     */
    suspend fun <T> conLaColaQuieta(bloque: suspend () -> T): T = mutex.withLock { bloque() }

    private suspend fun procesarCola(): ResultadoProceso {
        val alumnoId = sesion.alumnoId() ?: return ResultadoProceso.Terminado
        while (true) {
            if (sesion.alumnoId() != alumnoId) return ResultadoProceso.Terminado
            val fila = dao.primeraPendiente(alumnoId) ?: return ResultadoProceso.Terminado
            val elegibleDesde = fila.elegibleDesdeMillis
            if (elegibleDesde != null) {
                if (fila.estaRetenida(reloj())) return ResultadoProceso.Esperar(Instant.ofEpochMilli(elegibleDesde))
                // Desde acá la fila ya no se puede deshacer, aunque el reloj retroceda durante el envío
                // (D-80). Si no queda nada que liberar, se deshizo justo antes: se vuelve a leer la cola.
                if (dao.liberarRetencion(fila.seq) == 0) continue
            }
            when (val resultado = enviar(fila)) {
                ResultadoEnvio.Enviada -> dao.borrar(fila.seq)
                is ResultadoEnvio.Rechazada -> dao.marcarError(fila.seq, resultado.motivo)
                is ResultadoEnvio.Reintentable -> when {
                    !resultado.cuentaParaTope -> {
                        dao.registrarEspera(fila.seq, resultado.motivo)
                        return ResultadoProceso.Reintentar
                    }
                    // Sigue con la siguiente: la fila ya no traba la cola.
                    agotoLosReintentos(fila) -> dao.marcarError(fila.seq, MOTIVO_REINTENTOS_AGOTADOS)
                    else -> {
                        dao.registrarFallo(fila.seq, resultado.motivo)
                        return ResultadoProceso.Reintentar
                    }
                }
            }
        }
    }

    /**
     * Si el 5xx que acaba de recibir [fila] agota sus reintentos: es el número [MAX_INTENTOS_5XX] (o
     * uno posterior) y la fila tiene al menos [ANTIGUEDAD_MINIMA_PARA_AGOTAR]. La antigüedad evita
     * que una caída de unos minutos del backend, durante un entrenamiento en el que cada serie
     * dispara un envío, deje en ERROR la sesión y, detrás, todas sus series.
     */
    private fun agotoLosReintentos(fila: OutboxEntity): Boolean {
        val antiguedad = Duration.between(Instant.ofEpochMilli(fila.creadoEnMillis), reloj())
        return fila.intentos + 1 >= MAX_INTENTOS_5XX && antiguedad >= ANTIGUEDAD_MINIMA_PARA_AGOTAR
    }

    private suspend fun enviar(fila: OutboxEntity): ResultadoEnvio {
        val manejador = manejadoresPorTipo[fila.tipoOperacion]
            ?: return ResultadoEnvio.Rechazada(MOTIVO_TIPO_DESCONOCIDO)
        // Otra clave (Keystore perdido), dato alterado o copiado de otra fila: reintentar no lo
        // arregla. Ni el valor ni la causa se guardan ni se loguean (regla 9).
        val payload = try {
            cifrador.descifrar(fila)
        } catch (_: ClaveDeColaNoDisponible) {
            // El Keystore falló ahora, no la fila: se espera sin descartar nada y sin sumar al tope (D-80).
            return ResultadoEnvio.Reintentable(MOTIVO_CLAVE_NO_DISPONIBLE, cuentaParaTope = false)
        } ?: return ResultadoEnvio.Rechazada(MOTIVO_PAYLOAD_ILEGIBLE)
        return try {
            manejador.enviar(fila.copy(payload = payload))
            ResultadoEnvio.Enviada
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            clasificarHttp(e.code(), e.apiError(json)?.codigo, manejador)
        } catch (_: IOException) {
            ResultadoEnvio.Reintentable(MOTIVO_SIN_CONEXION, cuentaParaTope = false)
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
 * Clasificación de una respuesta no exitosa (D-55, D-75). El 401 llega acá solo si el refresh
 * automático ya falló: no es culpa de la fila, así que se reintenta y la cola espera el próximo login.
 *
 * [codigoApiRecibido] es el `codigo` del `ApiError` tal como llegó. Si no tiene la forma de un código
 * técnico ([FORMATO_CODIGO_API]) se descarta: `ultimoError` guarda solo `HTTP <código>`, así nunca
 * queda en la base un texto arbitrario del backend (regla 9).
 */
internal fun clasificarHttp(codigoHttp: Int, codigoApiRecibido: String?, manejador: ManejadorDeOperacion): ResultadoEnvio {
    val codigoApi = codigoApiRecibido?.takeIf { FORMATO_CODIGO_API.matches(it) }
    if (manejador.yaAplicada(codigoHttp, codigoApi)) return ResultadoEnvio.Enviada
    val motivo = if (codigoApi == null) "HTTP $codigoHttp" else "HTTP $codigoHttp $codigoApi"
    return when {
        codigoHttp == 401 || codigoHttp == 408 || codigoHttp == 429 ->
            ResultadoEnvio.Reintentable(motivo, cuentaParaTope = false)
        codigoHttp == 409 && codigoApi == CODIGO_CONFLICTO_CONCURRENCIA ->
            ResultadoEnvio.Reintentable(motivo, cuentaParaTope = false)
        codigoHttp in 400..499 -> ResultadoEnvio.Rechazada(motivo)
        else -> ResultadoEnvio.Reintentable(motivo, cuentaParaTope = true) // 5xx y cualquier otro no exitoso
    }
}

/** Forma de un `codigo` de `ApiError` que se puede guardar en `ultimoError` (D-75). */
internal val FORMATO_CODIGO_API = Regex("^[A-Z0-9_]{1,64}$")

/**
 * 5xx que puede recibir una fila antes de pasar a ERROR (D-75). Junto con
 * [ANTIGUEDAD_MINIMA_PARA_AGOTAR], una fila pasa a ERROR por este motivo solo si falló con 5xx al
 * menos 20 veces y sigue fallando cuando ya tiene un día.
 */
internal const val MAX_INTENTOS_5XX = 20

/** Antigüedad mínima (desde `creadoEn`) para que el tope de [MAX_INTENTOS_5XX] aplique (D-75). */
internal val ANTIGUEDAD_MINIMA_PARA_AGOTAR: Duration = Duration.ofHours(24)

/** `409` que se reintenta: otro request tenía el lock del mismo recurso (D-38, D-44). */
internal const val CODIGO_CONFLICTO_CONCURRENCIA = "CONFLICTO_CONCURRENCIA"

internal const val MOTIVO_SIN_CONEXION = "SIN_CONEXION"
internal const val MOTIVO_TIPO_DESCONOCIDO = "TIPO_DESCONOCIDO"
internal const val MOTIVO_JSON_INVALIDO = "JSON_INVALIDO"
internal const val MOTIVO_ERROR_LOCAL = "ERROR_LOCAL"
internal const val MOTIVO_PAYLOAD_ILEGIBLE = "PAYLOAD_ILEGIBLE"
internal const val MOTIVO_CLAVE_NO_DISPONIBLE = "CLAVE_NO_DISPONIBLE"
internal const val MOTIVO_REINTENTOS_AGOTADOS = "REINTENTOS_AGOTADOS"
