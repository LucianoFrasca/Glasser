package com.glasser.android.feature.entrenamiento.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject

/**
 * Aviso de fin del descanso con una alarma del sistema (D-82): suena aunque la app esté cerrada o la
 * pantalla bloqueada, sin un foreground service. Hay una sola alarma para toda la app (hay una sola
 * sesión en curso), así que programar reemplaza la anterior.
 */
interface AlarmaDeDescanso {

    /** Programa (o reprograma) el aviso para [finEn]. */
    fun programar(finEn: Instant)

    /** Cancela el aviso pendiente y quita la notificación de fin si quedó a la vista. */
    fun cancelar()
}

/**
 * [AlarmaDeDescanso] con `AlarmManager` (D-84). Con permiso de alarma exacta usa
 * `setExactAndAllowWhileIdle`, que suena a la hora aunque el teléfono esté en reposo (Doze). Sin ese
 * permiso (en Android 14 o más no se concede solo) usa `setAndAllowWhileIdle`: el sistema puede
 * demorarlo algunos minutos, pero la cuenta atrás de la pantalla no depende de la alarma.
 */
class AlarmaDeDescansoAlarmManager @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val notificacion: NotificacionDeDescanso,
) : AlarmaDeDescanso {

    private val alarmManager: AlarmManager
        get() = contexto.getSystemService(AlarmManager::class.java)

    override fun programar(finEn: Instant) {
        val enMillis = finEn.toEpochMilli()
        val pendiente = pendingIntent()
        // RTC: el fin es un instante del reloj de pared, el mismo con que la pantalla calcula el restante.
        if (puedeProgramarExacta()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, enMillis, pendiente)
                return
            } catch (_: SecurityException) {
                // El permiso se revocó entre la consulta y la llamada: sigue con la alarma inexacta.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, enMillis, pendiente)
    }

    override fun cancelar() {
        alarmManager.cancel(pendingIntent())
        notificacion.quitar()
    }

    private fun puedeProgramarExacta(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /** Siempre el mismo (mismo receptor y código): programar reemplaza y cancelar encuentra el anterior. */
    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        contexto,
        CODIGO_ALARMA,
        Intent(contexto, DescansoTerminadoReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val CODIGO_ALARMA = 0
    }
}
