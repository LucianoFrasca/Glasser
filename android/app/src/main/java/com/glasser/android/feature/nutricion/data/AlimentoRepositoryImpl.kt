package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.network.apiError
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDeCargaDeAlimento
import com.glasser.android.feature.nutricion.domain.NuevoAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.feature.nutricion.domain.esCodigoDeBarrasValido
import com.glasser.android.feature.nutricion.domain.validarNuevoAlimento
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
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * Alimentos con lo local primero (regla 1, spec 0.3; D-104). [buscar], [observarDeTuPlan] y
 * [observarUsadosAntes] leen de Room y la red solo suma: lo que traen [buscarEnLinea], [porCodigoDeBarras] y
 * [crear] se guarda en Room y esas lecturas lo emiten. Sin red, las llamadas en línea fallan al instante
 * ([Conectividad]), sin esperar un timeout, y nunca tocan lo local. Todo filtra por el alumnoId de la sesión.
 */
class AlimentoRepositoryImpl @Inject constructor(
    private val api: AlimentoApi,
    private val dao: AlimentoDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    private val conectividad: Conectividad,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AlimentoRepository {

    override fun buscar(texto: String): Flow<List<Alimento>> =
        local { alumnoId -> dao.buscar(alumnoId, normalizarBusqueda(texto.trim())) }

    override fun observarDeTuPlan(): Flow<List<Alimento>> = local { alumnoId -> dao.observarDelPlan(alumnoId, SUGERIDOS_MAX) }

    override fun observarUsadosAntes(): Flow<List<Alimento>> =
        local { alumnoId -> dao.observarUsadosAntes(alumnoId, SUGERIDOS_MAX) }

    /** Una lectura de Room de la cuenta de la sesión, con sus porciones; vacía sin sesión. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun local(consulta: (alumnoId: String) -> Flow<List<AlimentoEntity>>): Flow<List<Alimento>> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) {
                flowOf(emptyList())
            } else {
                consulta(alumnoId).map { alimentos -> conPorciones(alumnoId, alimentos) }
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
            guardarSiSigueLaSesion(alumnoId, respuesta.contenido.map { it.toEntidades(alumnoId) }) { ErrorDeAlimento.Inesperado() }
            PaginaEnLinea(pagina = respuesta.pagina, hayMas = respuesta.pagina + 1 < respuesta.totalPaginas)
        }
    }

    override suspend fun porCodigoDeBarras(codigo: String): Result<Alimento> = withContext(io) {
        if (!esCodigoDeBarrasValido(codigo)) return@withContext Result.failure(ErrorDeAlimento.CodigoInvalido())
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
                    guardarSiSigueLaSesion(alumnoId, listOf(alimento)) { ErrorDeAlimento.Inesperado() }
                    alimento.toDomain()
                }
                respuesta.code() == NO_ENCONTRADO -> throw ErrorDeAlimento.NoEncontrado()
                else -> throw ErrorDeAlimento.Inesperado()
            }
        }
    }

    override suspend fun crear(alimento: NuevoAlimento): Result<Alimento> = withContext(io) {
        validarNuevoAlimento(alimento)?.let { return@withContext Result.failure(it) }
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeCargaDeAlimento.Inesperado())
        if (!conectividad.hayConexion()) return@withContext Result.failure(ErrorDeCargaDeAlimento.SinConexion())
        val codigo = alimento.codigoLimpio
        val cuerpo = CrearAlimentoRequestDto(
            nombre = alimento.nombreLimpio,
            marca = alimento.marcaLimpia,
            codigoBarras = codigo,
            porcion = with(alimento.macrosPor100Gramos) {
                PorcionRequestDto(
                    descripcion = PORCION_100_G,
                    gramos = GRAMOS_100_CENTESIMAS,
                    kcal = kcalCentesimas,
                    proteinas = proteinasCentesimas,
                    carbohidratos = carbohidratosCentesimas,
                    grasas = grasasCentesimas,
                )
            },
        )
        try {
            val creado = api.crear(cuerpo).toEntidades(alumnoId)
            // El backend lo crea MANUAL y con el código pedido; si no, no se guarda una copia que no es lo cargado.
            if (creado.alimento.fuente != FUENTE_MANUAL || creado.alimento.codigoBarras != codigo || creado.porciones.isEmpty()) {
                throw ErrorDeCargaDeAlimento.Inesperado()
            }
            guardarSiSigueLaSesion(alumnoId, listOf(creado)) { ErrorDeCargaDeAlimento.Inesperado() }
            Result.success(creado.toDomain())
        } catch (e: ErrorDeCargaDeAlimento) {
            Result.failure(e)
        } catch (_: IOException) {
            Result.failure(ErrorDeCargaDeAlimento.SinConexion())
        } catch (e: HttpException) {
            Result.failure(if (esCodigoRepetido(e, codigo)) ErrorDeCargaDeAlimento.CodigoYaCargado() else ErrorDeCargaDeAlimento.Inesperado())
        } catch (_: SerializationException) {
            Result.failure(ErrorDeCargaDeAlimento.Inesperado())
        }
    }

    /**
     * El `400` de un código repetido (D-52) es un `ApiError` `VALIDACION` sin detalles por campo: el resto de
     * las validaciones del request traen detalles, y el cliente ya las cumplió. Sin código no puede ser eso.
     */
    private fun esCodigoRepetido(e: HttpException, codigo: String?): Boolean {
        if (codigo == null || e.code() != SOLICITUD_INVALIDA) return false
        val error = e.apiError(json) ?: return false
        return error.codigo == VALIDACION && error.detalles.isEmpty()
    }

    /** Arma los alimentos con sus porciones, de la misma cuenta. */
    private suspend fun conPorciones(alumnoId: String, alimentos: List<AlimentoEntity>): List<Alimento> {
        if (alimentos.isEmpty()) return emptyList()
        val porciones = dao.porcionesDe(alumnoId, alimentos.map { it.id }).groupBy { it.alimentoId }
        return alimentos.map { AlimentoConPorciones(it, porciones[it.id].orEmpty()).toDomain() }
    }

    /**
     * Guarda los alimentos y sus porciones en una transacción, solo si la sesión sigue siendo de [alumnoId]:
     * si el logout corrió con la respuesta en vuelo, no se escribe nada del alumno anterior (D-57) y se tira
     * el error de [sinSesion].
     */
    private suspend fun guardarSiSigueLaSesion(
        alumnoId: String,
        alimentos: List<AlimentoConPorciones>,
        sinSesion: () -> Exception,
    ) {
        if (alimentos.isEmpty()) return
        transaccion {
            if (sesion.alumnoId() != alumnoId) throw sinSesion()
            dao.guardarAlimentos(alimentos.map { it.alimento })
            dao.guardarPorciones(alimentos.flatMap { it.porciones })
        }
    }

    /** Traduce los fallos de una búsqueda en línea. Nunca deja pasar una excepción de red. */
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
        const val SOLICITUD_INVALIDA = 400
        const val VALIDACION = "VALIDACION"

        /** Cotas de `GET /api/alimentos` en el backend: texto de hasta 100 caracteres y página de 0 a 1000. */
        const val TEXTO_MAX = 100
        const val PAGINA_MAX = 1000

        /** Cuántos alimentos muestran "De tu plan" y "Usados antes" (spec 5.4). */
        const val SUGERIDOS_MAX = 10

        /** La única porción de un alimento cargado a mano: los valores de la etiqueta por 100 g (spec 7). */
        const val PORCION_100_G = "100 g"
        const val GRAMOS_100_CENTESIMAS = 10_000L
    }
}
