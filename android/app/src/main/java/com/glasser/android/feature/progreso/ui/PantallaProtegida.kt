package com.glasser.android.feature.progreso.ui

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/** La actividad que envuelve a este contexto, o `null` en un contexto que no es de una actividad. */
internal tailrec fun Context.actividad(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.actividad()
    else -> null
}

/** Cuántas pantallas piden ahora ser protegidas. Solo se toca desde el hilo principal. */
private var pantallasQuePiden = 0

/**
 * Mientras esta composición esté en pantalla, la ventana no se puede capturar ni grabar (`FLAG_SECURE`) y, desde Android 13, tampoco
 * aparece en la vista previa de apps recientes. Lo usan Nueva foto y la foto ampliada: son fotos del cuerpo, un dato de salud (D-149).
 * Se cuenta cuántas la piden: al pasar de una a otra, la que entra se compone antes de que la que sale se libere, y sin la cuenta la
 * que sale desprotegería a la que entra. No cubre los diálogos (son otra ventana).
 */
@Composable
internal fun PantallaProtegida() {
    val actividad = LocalContext.current.actividad()
    DisposableEffect(actividad) {
        if (actividad == null) return@DisposableEffect onDispose { }
        if (pantallasQuePiden++ == 0) proteger(actividad, activar = true)
        onDispose { if (--pantallasQuePiden == 0) proteger(actividad, activar = false) }
    }
}

private fun proteger(actividad: ComponentActivity, activar: Boolean) {
    if (activar) {
        actividad.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        actividad.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) actividad.setRecentsScreenshotEnabled(!activar)
}
