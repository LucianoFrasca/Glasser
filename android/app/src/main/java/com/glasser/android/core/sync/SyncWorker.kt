package com.glasser.android.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.glasser.android.core.datastore.SesionActual
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.Instant

/**
 * Envía la cola de salida. Toda la lógica está en [ProcesadorOutbox] (testeable sin Android); el
 * worker solo traduce su resultado para WorkManager. Lo usan el trabajo único, el diferido y el
 * periódico que programa [ProgramadorSync]. Si la pasada deja la cola vacía, avisa a los [AlVaciarLaCola]
 * registrados (D-170).
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted contexto: Context,
    @Assisted parametros: WorkerParameters,
    private val procesador: ProcesadorOutbox,
    private val programador: ProgramadorSync,
    private val sesion: SesionActual,
    private val reloj: () -> Instant,
    private val alVaciarLaCola: Set<@JvmSuppressWildcards AlVaciarLaCola>,
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val alumnoAlEmpezar = sesion.alumnoId()
        val resultado = procesador.procesar()
        val mismaSesion = sesion.alumnoId() == alumnoAlEmpezar
        avisarSiLaColaQuedoVacia(resultado, mismaSesion, alVaciarLaCola)
        return when (val accion = accionTrasProcesar(resultado, runAttemptCount, reloj(), mismaSesion)) {
            AccionDelWorker.Terminar -> Result.success()
            AccionDelWorker.Reintentar -> Result.retry()
            AccionDelWorker.Abandonar -> Result.failure()
            is AccionDelWorker.ProgramarEn -> {
                // La fila retenida sigue en Room; el trabajo diferido la retoma cuando sea elegible (D-77).
                programador.sincronizarEn(accion.espera)
                Result.success()
            }
        }
    }
}

internal sealed interface AccionDelWorker {
    data object Terminar : AccionDelWorker
    data object Reintentar : AccionDelWorker
    data object Abandonar : AccionDelWorker

    /** Programar otra pasada dentro de [espera] y terminar esta con éxito. */
    data class ProgramarEn(val espera: Duration) : AccionDelWorker
}

/**
 * Tope de ejecuciones seguidas con fallos reintentables. Con backoff exponencial desde 30 s, la
 * décima llega unas 4 horas después de la primera. Al abandonar, la fila sigue PENDIENTE: la retoman
 * el trabajo periódico, el próximo registro o la próxima apertura de la app (D-55).
 */
internal const val MAX_EJECUCIONES = 10

/**
 * [intentoActual] es `runAttemptCount`: 0 en la primera ejecución. Una espera por una fila retenida no
 * es un fallo: termina con éxito y programa la próxima pasada para [ResultadoProceso.Esperar.hasta],
 * o para ya si [ahora] ya la pasó. Si la sesión cambió durante la pasada ([mismaSesion] es `false`: hubo
 * logout o entró otra cuenta), no se programa nada: el logout ya canceló el trabajo y uno nuevo lo
 * reprogramaría para la cuenta equivocada (D-80).
 */
internal fun accionTrasProcesar(
    resultado: ResultadoProceso,
    intentoActual: Int,
    ahora: Instant,
    mismaSesion: Boolean,
): AccionDelWorker =
    when (resultado) {
        ResultadoProceso.Terminado -> AccionDelWorker.Terminar
        ResultadoProceso.Reintentar ->
            if (intentoActual + 1 >= MAX_EJECUCIONES) AccionDelWorker.Abandonar else AccionDelWorker.Reintentar
        is ResultadoProceso.Esperar ->
            if (mismaSesion) {
                AccionDelWorker.ProgramarEn(Duration.between(ahora, resultado.hasta).coerceAtLeast(Duration.ZERO))
            } else {
                AccionDelWorker.Terminar
            }
    }
