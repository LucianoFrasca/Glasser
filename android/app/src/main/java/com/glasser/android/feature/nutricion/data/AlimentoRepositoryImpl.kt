package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.feature.rutinas.data.normalizarBusqueda
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/**
 * Alimentos con lo local primero (regla 1, spec 0.3; D-104). [buscar] lee de Room y la red solo suma: lo
 * que traen [buscarEnLinea] y [porCodigoDeBarras] se guarda en Room y [buscar] lo emite. Sin red, las
 * llamadas en línea fallan al instante con [ErrorDeAlimento.SinConexion] ([Conectividad]), sin esperar
 * un timeout, y nunca tocan lo local. Todo filtra por el alumnoId de la sesión.
 */
class AlimentoRepositoryImpl @Inject constructor(
    private val api: AlimentoApi,
    private val dao: AlimentoDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    private val conectividad: Conectividad,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AlimentoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun buscar(texto: String): Flow<List<Alimento>> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(emptyList())
        } else {
            dao.buscar(alumnoId, normalizarBusqueda(texto.trim())).map { alimentos -> conPorciones(alumnoId, alimentos) }
        }
    }.flowOn(io)

    override suspend fun buscarEnLinea(texto: String, pagina: Int): Result<PaginaEnLinea> = withContext(io) {
        val textoLimpio = texto.trim()
        if (textoLimpio.length > TEXTO_MAX || pagina !in 0..PAGINA_MAX) {
            return@withContext Result.failure(ErrorDeAlimento.BusquedaInvalida())
        }
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeAlimento.Inesperado())
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeAlimento.SinConexion())
        enLinea {
            val respuesta = api.buscar(textoLimpio, pagina)
            guardarSiSigueLaSesion(alumnoId, respuesta.contenido.map { it.toEntidades(alumnoId) })
            PaginaEnLinea(pagina = respuesta.pagina, hayMas = respuesta.pagina + 1 < respuesta.totalPaginas)
        }
    }

    override suspend fun porCodigoDeBarras(codigo: String): Result<Alimento> = withContext(io) {
        if (!FORMATO_CODIGO.matches(codigo)) return@withContext Result.failure(ErrorDeAlimento.CodigoInvalido())
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeAlimento.Inesperado())
        dao.porCodigoDeBarras(alumnoId, codigo)?.let { return@withContext Result.success(conPorciones(alumnoId, listOf(it)).single()) }
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeAlimento.SinConexion())
        enLinea {
            val respuesta = api.porCodigoDeBarras(codigo)
            when {
                respuesta.isSuccessful -> {
                    val alimento = (respuesta.body() ?: throw SerializationException("Respuesta 2xx sin cuerpo")).toEntidades(alumnoId)
                    // Un alimento con otro código que el pedido no se guarda: no se mezcla con lo que el alumno escaneó.
                    if (alimento.alimento.codigoBarras != codigo) throw ErrorDeAlimento.Inesperado()
                    guardarSiSigueLaSesion(alumnoId, listOf(alimento))
                    alimento.toDomain()
                }
                respuesta.code() == NO_ENCONTRADO -> throw ErrorDeAlimento.NoEncontrado()
                else -> throw ErrorDeAlimento.Inesperado()
            }
        }
    }

    /** Arma los alimentos con sus porciones, de la misma cuenta. */
    private suspend fun conPorciones(alumnoId: String, alimentos: List<AlimentoEntity>): List<Alimento> {
        if (alimentos.isEmpty()) return emptyList()
        val porciones = dao.porcionesDe(alumnoId, alimentos.map { it.id }).groupBy { it.alimentoId }
        return alimentos.map { AlimentoConPorciones(it, porciones[it.id].orEmpty()).toDomain() }
    }

    /**
     * Guarda los alimentos y sus porciones en una transacción, solo si la sesión sigue siendo de [alumnoId]
     * (si el logout corrió con la respuesta en vuelo, no se escribe nada del alumno anterior, D-57).
     */
    private suspend fun guardarSiSigueLaSesion(alumnoId: String, alimentos: List<AlimentoConPorciones>) {
        if (alimentos.isEmpty()) return
        transaccion {
            if (sesion.alumnoId() != alumnoId) throw ErrorDeAlimento.Inesperado()
            dao.guardarAlimentos(alimentos.map { it.alimento })
            dao.guardarPorciones(alimentos.flatMap { it.porciones })
        }
    }

    /** Traduce los fallos de una llamada en línea. Nunca deja pasar una excepción de red. */
    private suspend fun <T> enLinea(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (e: ErrorDeAlimento) {
        Result.failure(e)
    } catch (_: IOException) {
        Result.failure(ErrorDeAlimento.SinConexion())
    } catch (_: HttpException) {
        Result.failure(ErrorDeAlimento.Inesperado())
    } catch (_: SerializationException) {
        Result.failure(ErrorDeAlimento.Inesperado())
    }

    private companion object {
        const val NO_ENCONTRADO = 404

        /** Cotas de `GET /api/alimentos` en el backend: texto de hasta 100 caracteres y página de 0 a 1000. */
        const val TEXTO_MAX = 100
        const val PAGINA_MAX = 1000

        /** Solo dígitos, de 8 a 14 (`CODIGO_BARRAS_REGEX` del backend). */
        val FORMATO_CODIGO = Regex("^[0-9]{8,14}$")
    }
}
