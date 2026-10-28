package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeDescanso
import com.glasser.android.feature.entrenamiento.domain.descansoTrasSerie
import com.glasser.android.feature.entrenamiento.domain.sumar30s
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Cronómetro de descanso (D-82 a D-85). Lee y escribe solo Room, sin red ni cola de salida.
 *
 * - Lecturas filtradas por el alumnoId de la sesión; sin sesión de alumno emiten `null`.
 * - Escrituras en una transacción que vuelve a leer la sesión (si el logout la cerró mientras tanto, no
 *   escribe nada). La alarma se programa o se cancela al terminar la transacción, nunca dentro: si se
 *   revirtiera, no quedaría una alarma para un descanso que no existe. Una alarma que quede de más (dos
 *   operaciones que se cruzan) no avisa de más: el receptor vuelve a leer Room ([AvisoDeDescanso]).
 * - La hora se guarda en milisegundos.
 */
class DescansoRepositoryImpl @Inject constructor(
    private val dao: DescansoDao,
    private val entrenamientoDao: EntrenamientoDao,
    private val transaccion: TransactionRunner,
    private val alarma: AlarmaDeDescanso,
    private val sesion: SesionActual,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DescansoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observar(): Flow<Descanso?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(null) else dao.observar(alumnoId).map { it?.toDomain() }
    }

    override suspend fun reabrir(): Descanso? = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext null
        val fila = dao.actual(alumnoId) ?: return@withContext null
        val ahora = ahora()
        if (fila.finEnMillis > ahora.toEpochMilli()) {
            // Sigue corriendo: la alarma se pudo haber perdido (reinicio, app forzada a cerrar).
            alarma.programar(Instant.ofEpochMilli(fila.finEnMillis))
            fila.toDomain()
        } else {
            // Terminó sin que la app lo viera: se da por avisado y no se avisa más.
            if (dao.marcarAvisado(alumnoId, ahora.toEpochMilli()) > 0) alarma.cancelar()
            fila.copy(avisado = true).toDomain()
        }
    }

    override suspend fun iniciar(serieId: String): Result<Descanso?> {
        val resultado = escribir { alumnoId, ahora ->
            val serie = entrenamientoDao.serie(serieId, alumnoId) ?: throw ErrorDeDescanso.SerieNoEncontrada()
            val sesionDeLaSerie = entrenamientoDao.entrenamiento(serie.entrenamientoId, alumnoId)
            if (sesionDeLaSerie?.estado != EstadoEntrenamiento.EN_CURSO) throw ErrorDeDescanso.SerieNoEncontrada()
            // Solo la última: una serie vieja no reabre un descanso ya superado.
            if (entrenamientoDao.maximoOrden(serie.entrenamientoId, alumnoId) != serie.orden) {
                throw ErrorDeDescanso.SerieNoEncontrada()
            }
            val series = entrenamientoDao.seriesConEnvio(serie.entrenamientoId, alumnoId).map { it.toDomain() }
            // Los ejercicios de la sesión con sus reemplazos y extras: un extra también descansa (D-96).
            val ejercicios = sesionDeLaSerie.toDomain(entrenamientoDao.ejerciciosDeSesion(serie.entrenamientoId, alumnoId))
                .ejercicios
            val duracion = descansoTrasSerie(ejercicios, series, series.single { it.id == serieId })
            if (duracion == null) {
                dao.borrar(alumnoId)
                return@escribir null
            }
            val descanso = Descanso(
                entrenamientoId = serie.entrenamientoId,
                serieId = serieId,
                finEn = ahora.plus(duracion),
                total = duracion,
                avisoDado = false,
            )
            dao.guardar(descanso.toEntity(alumnoId))
            descanso
        }
        resultado.onSuccess { descanso -> if (descanso == null) alarma.cancelar() else alarma.programar(descanso.finEn) }
        return resultado
    }

    override suspend fun sumar30s(): Result<Descanso> {
        val resultado = escribir { alumnoId, ahora ->
            val actual = dao.actual(alumnoId) ?: throw ErrorDeDescanso.SinDescanso()
            val extendido = actual.toDomain().sumar30s(ahora) ?: throw ErrorDeDescanso.NoSePuedeSumar()
            dao.guardar(extendido.toEntity(alumnoId))
            extendido
        }
        resultado.onSuccess { alarma.programar(it.finEn) }
        return resultado
    }

    override suspend fun omitir(): Result<Unit> {
        val resultado = escribir { alumnoId, _ -> dao.borrar(alumnoId) }
        // Aunque no hubiera fila: no cuesta nada y no deja una alarma suelta.
        return resultado.onSuccess { alarma.cancelar() }.map { }
    }

    private fun ahora(): Instant = Instant.ofEpochMilli(reloj().toEpochMilli())

    /**
     * Corre [bloque] en una transacción con el alumnoId de la sesión y la hora actual (en milisegundos).
     * La sesión se vuelve a leer dentro. Un [ErrorDeDescanso] revierte todo.
     */
    private suspend fun <T> escribir(bloque: suspend (alumnoId: String, ahora: Instant) -> T): Result<T> =
        withContext(io) {
            val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeDescanso.SinSesion())
            val ahora = ahora()
            try {
                Result.success(
                    transaccion {
                        if (sesion.alumnoId() != alumnoId) throw ErrorDeDescanso.SinSesion()
                        bloque(alumnoId, ahora)
                    },
                )
            } catch (e: ErrorDeDescanso) {
                Result.failure(e)
            }
        }
}
