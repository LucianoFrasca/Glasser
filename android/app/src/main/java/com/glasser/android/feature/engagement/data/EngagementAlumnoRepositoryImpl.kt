package com.glasser.android.feature.engagement.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementAlumnoRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.Racha
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.lunesDe
import java.io.IOException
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Racha, zona horaria y resumen semanal del alumno (D-165 a D-170).
 *
 * - Lecturas: flujos de Room con el alumnoId de la sesión, que se rearman si la sesión cambia.
 * - `refrescar*` bajan del backend y escriben Room en una transacción que vuelve a leer la sesión: una
 *   respuesta que llega después de un logout no se escribe. Sin cálculo local de la racha (engagement.md 0.3).
 * - Un `409` de consentimiento en el resumen borra los resúmenes propios cacheados: llevan el peso.
 * - La zona horaria se informa solo si cambió respecto de la última informada por ese alumno (D-169).
 */
class EngagementAlumnoRepositoryImpl @Inject constructor(
    private val api: EngagementApi,
    private val rachaDao: RachaDao,
    private val resumenDao: ResumenSemanalDao,
    private val transaccion: TransactionRunner,
    private val sesion: SesionActual,
    private val zonasInformadas: ZonasInformadas,
    private val zonaDelDispositivo: ZonaDelDispositivo,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : EngagementAlumnoRepository {

    /** Dos aperturas seguidas de Hoy no mandan dos veces la misma zona. */
    private val zona = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRacha(): Flow<Racha?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(null) else rachaDao.observar(alumnoId).map { it?.toDomain() }.flowOn(io)
    }

    override suspend fun refrescarRacha(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        enLinea(json) {
            val racha = api.racha().toEntity(alumnoId, reloj())
            escribirSiSigueLaSesion(alumnoId) { rachaDao.guardar(racha) }
        }
    }

    override suspend fun informarZonaHoraria(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        zona.withLock {
            val actual = zonaDelDispositivo.actual()
            if (zonasInformadas.ultima(alumnoId) == actual) return@withLock Result.success(Unit)
            enLinea(json) {
                api.cambiarZonaHoraria(ZonaHorariaRequestDto(actual))
                try {
                    if (sesion.alumnoId() == alumnoId) zonasInformadas.guardar(alumnoId, actual)
                } catch (_: IOException) {
                    // El backend ya la tiene: si no se pudo anotar, la próxima vez se vuelve a mandar (es idempotente).
                }
                // Un logout entre el chequeo y el guardado puede dejar esta zona escrita: se acepta (D-169).
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarResumen(semana: LocalDate): Flow<ResumenSemanal?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(null)
        } else {
            resumenDao.observar(alumnoId, lunesDe(semana).toString()).map { it?.toDomain() }.flowOn(io)
        }
    }

    override suspend fun refrescarResumen(semana: LocalDate?): Result<DescargaDeResumen> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeEngagement.SinSesion())
        val lunes = semana?.let(::lunesDe)
        val resultado = enLinea(json) {
            val respuesta = api.resumenPropio(lunes?.toString()).resumenOSinContenido()
            guardarResumenDescargado(resumenDao, alumnoId, lunes, respuesta?.toEntity(alumnoId, reloj())) { escritura ->
                escribirSiSigueLaSesion(alumnoId, escritura)
            }
        }
        if (resultado.exceptionOrNull() is ErrorDeEngagement.SinConsentimiento) {
            // Sin consentimiento el backend no muestra el peso (RNF-27): tampoco queda la copia local.
            transaccion {
                if (sesion.alumnoId() == alumnoId) resumenDao.borrarDelAlumno(alumnoId)
            }
        }
        resultado
    }

    private suspend fun escribirSiSigueLaSesion(alumnoId: String, escritura: suspend () -> Unit) {
        val escrito = transaccion {
            if (sesion.alumnoId() == alumnoId) {
                escritura()
                true
            } else {
                false
            }
        }
        if (!escrito) throw ErrorDeEngagement.SinSesion()
    }
}

/**
 * Guarda en Room lo que respondió el backend para un resumen y dice cómo terminó. Con `204` y una semana
 * pedida, borra la copia de esa semana: el backend ya no la muestra (pasó el límite de 12 semanas, o para el
 * coach el alumno se pausó), así que no se cachea como si existiera. Lo comparten los dos repositorios.
 */
internal suspend fun guardarResumenDescargado(
    resumenDao: ResumenSemanalDao,
    alumnoId: String,
    lunesPedido: LocalDate?,
    resumen: ResumenSemanalEntity?,
    escribir: suspend (suspend () -> Unit) -> Unit,
): DescargaDeResumen {
    if (resumen == null) {
        if (lunesPedido != null) escribir { resumenDao.borrar(alumnoId, lunesPedido.toString()) }
        return DescargaDeResumen.SinResumen
    }
    // Una semana distinta de la pedida no se guarda: la pantalla esperaría otra y vería la equivocada.
    require(lunesPedido == null || resumen.semanaInicio == lunesPedido.toString()) { "El resumen es de otra semana" }
    escribir { resumenDao.guardar(resumen) }
    return DescargaDeResumen.Disponible(LocalDate.parse(resumen.semanaInicio))
}
