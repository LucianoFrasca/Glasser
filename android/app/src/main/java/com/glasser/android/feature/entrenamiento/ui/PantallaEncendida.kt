package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/** Cuántas pantallas piden ahora mantener la pantalla encendida. Solo se toca desde el hilo principal. */
private var pantallasQuePiden = 0

/**
 * Mantiene la pantalla encendida mientras esta composición esté en pantalla (Sesión y Registrar serie,
 * spec 0.1) y la libera al salir. Se cuenta cuántas la piden: al pasar de Sesión a Registrar serie, la
 * segunda se compone antes de que la primera salga, y sin la cuenta la que sale apagaría la bandera
 * de la que entra.
 */
@Composable
internal fun MantenerPantallaEncendida() {
    val view = LocalView.current
    DisposableEffect(view) {
        pantallasQuePiden++
        view.keepScreenOn = true
        onDispose {
            pantallasQuePiden--
            if (pantallasQuePiden == 0) view.keepScreenOn = false
        }
    }
}
