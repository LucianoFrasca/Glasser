package com.glasser.android.feature.entrenamiento.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.glasser.android.MainActivity
import com.glasser.android.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Notificación de fin del descanso (D-85). Es una sola para toda la app. */
interface NotificacionDeDescanso {

    /** Muestra el aviso. Sin permiso de notificaciones (Android 13 o más) no hace nada. */
    fun mostrar()

    /** Quita el aviso si quedó a la vista. */
    fun quitar()
}

/**
 * [NotificacionDeDescanso] del sistema. Canal propio con sonido y vibración cortos. El texto es
 * genérico: no dice qué serie, ejercicio ni peso (regla 9), y además es privada en la pantalla de
 * bloqueo. Tocarla abre la app, que muestra el cronómetro en "Terminado".
 */
class NotificacionDeDescansoSistema @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : NotificacionDeDescanso {

    override fun mostrar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            contexto.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = contexto.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(canal())
        val notificacion = Notification.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_dumbbell)
            .setContentTitle(contexto.getString(R.string.descanso_notificacion_titulo))
            .setContentText(contexto.getString(R.string.descanso_notificacion_texto))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(abrirLaApp())
            .setAutoCancel(true)
            .build()
        manager.notify(ID_NOTIFICACION, notificacion)
    }

    override fun quitar() {
        contexto.getSystemService(NotificationManager::class.java).cancel(ID_NOTIFICACION)
    }

    /**
     * Importancia alta: suena, vibra y aparece arriba aunque el alumno esté en otra app. El sonido es el
     * de notificación del sistema; la vibración, dos pulsos cortos. Crear un canal que ya existe no
     * cambia lo que el usuario haya configurado.
     */
    private fun canal(): NotificationChannel =
        NotificationChannel(CANAL, contexto.getString(R.string.descanso_canal_nombre), NotificationManager.IMPORTANCE_HIGH)
            .apply {
                description = contexto.getString(R.string.descanso_canal_descripcion)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }

    /** Como tocar el ícono: trae al frente la tarea de la app si ya existe, o la abre. */
    private fun abrirLaApp(): PendingIntent {
        val intent = Intent(contexto, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return PendingIntent.getActivity(contexto, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val ID_NOTIFICACION = 1
        const val CANAL = "descanso"
    }
}
