package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.datastore.SesionActual
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Lo que hace el receptor de la alarma ([DescansoTerminadoReceiver]) cuando suena (D-84). Está
 * aparte del receptor para probarlo sin Android.
 */
class AvisoDeDescanso @Inject constructor(
    private val dao: DescansoDao,
    private val alarma: AlarmaDeDescanso,
    private val notificacion: NotificacionDeDescanso,
    private val sesion: SesionActual,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    /**
     * Muestra la notificación si hay un descanso del alumno de la sesión, ya terminó y nadie lo avisó.
     * Lo marca avisado en la misma sentencia, así no se avisa dos veces ni se repite al reabrir. Si
     * todavía no terminó (la alarma se adelantó o quedó una vieja), la reprograma para su fin. Sin
     * sesión de alumno, sin descanso o ya avisado, no avisa: el logout, omitir o la serie siguiente lo
     * cortaron.
     *
     * Un logout puede cruzarse entre que se marca el descanso y se publica la notificación. Por eso se
     * vuelve a leer la sesión antes de mostrarla y después: si ya no es la del alumno del descanso, se
     * quita. El logout borra la sesión antes de quitar la notificación, así que una publicada después de
     * esa limpieza la ve cambiada y se quita sola.
     */
    suspend fun alSonar() = withContext(io) {
        val alumnoId = marcarSiTermino() ?: return@withContext
        if (!sigueLaSesionDe(alumnoId)) {
            notificacion.quitar()
            return@withContext
        }
        notificacion.mostrar()
        if (!sigueLaSesionDe(alumnoId)) notificacion.quitar()
    }

    /** El alumno cuyo descanso se marcó avisado ahora, o `null` si no hay que avisar. */
    private suspend fun marcarSiTermino(): String? {
        val alumnoId = sesion.alumnoId() ?: return null
        val descanso = dao.actual(alumnoId) ?: return null
        val ahora = reloj().toEpochMilli()
        if (descanso.finEnMillis > ahora) {
            alarma.programar(Instant.ofEpochMilli(descanso.finEnMillis))
            return null
        }
        return alumnoId.takeIf { dao.marcarAvisado(it, ahora) > 0 }
    }

    private suspend fun sigueLaSesionDe(alumnoId: String): Boolean = sesion.alumnoId() == alumnoId
}
