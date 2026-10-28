package com.glasser.android.feature.entrenamiento.ui

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Lo que el sistema le impide hacer al aviso de fin del descanso, para decírselo al alumno en el Cronómetro sin
 * bloquear nada (D-88 y D-90). Con las dos en `false` el aviso funciona completo.
 *
 * @property notificacionesDenegadas rechazó el permiso de notificaciones (Android 13 o más): el aviso con la app
 * en segundo plano no se ve.
 * @property faltaAvisoPuntual no tiene el permiso de alarma exacta (Android 12 o más): con la pantalla bloqueada
 * el sistema puede demorar el aviso unos minutos (D-84).
 */
data class AvisosDelSistema(
    val notificacionesDenegadas: Boolean = false,
    val faltaAvisoPuntual: Boolean = false,
)

/**
 * Pide el permiso de notificaciones la primera vez que se abre el Cronómetro, cuando el alumno ya está viendo el
 * descanso y no antes de guardar su primera serie (D-88), y devuelve el estado de los avisos.
 *
 * Se pide una sola vez y sin insistir: si ya está concedido, o si el alumno ya lo rechazó antes (el sistema lo
 * informa con `shouldShowRequestPermissionRationale`), no se vuelve a pedir. Rechazarlo no cambia nada del
 * cronómetro, que funciona igual y muestra "Terminado" al volver. Los estados se vuelven a leer al volver a la
 * pantalla, por si el alumno activó algo en Ajustes. En Android 12 o menos no hay permiso que pedir.
 */
@Composable
internal fun rememberAvisosDelSistema(): AvisosDelSistema {
    val context = LocalContext.current
    var notificacionesDenegadas by remember { mutableStateOf(false) }
    var faltaAvisoPuntual by remember { mutableStateOf(context.faltaAvisoPuntual()) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        notificacionesDenegadas = !concedido
    }
    LaunchedEffect(Unit) {
        if (context.notificacionesConcedidas()) return@LaunchedEffect
        val actividad = context.buscarActividad()
        val yaRechazado = actividad != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(actividad, Manifest.permission.POST_NOTIFICATIONS)
        if (yaRechazado) notificacionesDenegadas = true else pedir.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (context.notificacionesConcedidas()) notificacionesDenegadas = false
        faltaAvisoPuntual = context.faltaAvisoPuntual()
    }
    return AvisosDelSistema(notificacionesDenegadas, faltaAvisoPuntual)
}

/** Abre la pantalla de Ajustes donde se permite el aviso puntual (alarma exacta) para esta app. */
internal fun Context.abrirAjustesDeAvisoPuntual() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", packageName, null))
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Un dispositivo sin esa pantalla: el aviso sigue funcionando, solo que sin puntualidad garantizada.
    }
}

private fun Context.notificacionesConcedidas(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun Context.faltaAvisoPuntual(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private tailrec fun Context.buscarActividad(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.buscarActividad()
    else -> null
}
