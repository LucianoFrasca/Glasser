package com.glasser.android.feature.entrenamiento.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.glasser.android.core.common.AlcanceDeApp
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Recibe la alarma de fin del descanso (D-84). No está exportado: solo lo dispara el `PendingIntent`
 * propio de [AlarmaDeDescansoAlarmManager]. Lee Room fuera del hilo principal con `goAsync` y, si el
 * descanso sigue vigente y nadie lo avisó, muestra la notificación ([AvisoDeDescanso]).
 */
class DescansoTerminadoReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencias {
        fun aviso(): AvisoDeDescanso

        @AlcanceDeApp
        fun alcance(): CoroutineScope
    }

    override fun onReceive(context: Context, intent: Intent) {
        val dependencias = EntryPointAccessors.fromApplication(context, Dependencias::class.java)
        val pendiente = goAsync()
        dependencias.alcance().launch {
            try {
                atenderAlarma(dependencias.aviso())
            } finally {
                pendiente.finish()
            }
        }
    }
}

/**
 * Corre el aviso sin dejar que una falla (Room, DataStore o el sistema de notificaciones) llegue al
 * alcance de la app: si falla, no se avisa y no se registra nada, porque el mensaje de la excepción
 * puede traer datos del alumno (regla 9). La cuenta atrás no se pierde: el fin está en Room y la
 * pantalla lo muestra "Terminado" al volver. La cancelación se propaga.
 */
internal suspend fun atenderAlarma(aviso: AvisoDeDescanso) {
    try {
        aviso.alSonar()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Sin aviso y sin log (regla 9).
    }
}
