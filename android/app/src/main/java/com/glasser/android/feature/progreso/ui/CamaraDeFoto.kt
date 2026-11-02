package com.glasser.android.feature.progreso.ui

import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * La vista previa de la cámara de Progreso (CameraX). Se enlaza al ciclo de vida de la pantalla con [controlador] y se
 * libera al salir de la composición. Se ve entera (`FIT_CENTER`), así lo que se ve es lo que se guarda. El disparador, el
 * giro y los fallos los maneja la pantalla con el mismo [controlador].
 */
@Composable
internal fun CamaraDeFoto(controlador: LifecycleCameraController, modifier: Modifier = Modifier) {
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo, controlador) {
        controlador.bindToLifecycle(ciclo)
        onDispose { controlador.unbind() }
    }
    AndroidView(
        factory = { contexto ->
            PreviewView(contexto).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                controller = controlador
            }
        },
        modifier = modifier,
    )
}
