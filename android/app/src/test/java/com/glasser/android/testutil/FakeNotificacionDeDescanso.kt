package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.NotificacionDeDescanso

/** [NotificacionDeDescanso] que guarda si está a la vista y registra las llamadas, en orden. */
class FakeNotificacionDeDescanso : NotificacionDeDescanso {

    var visible = false
        private set

    val llamadas = mutableListOf<String>()

    /** Se corre al mostrar, después de publicarla (para simular lo que pasa justo después). */
    var alMostrar: () -> Unit = {}

    /** Si no es `null`, mostrar falla con esta excepción sin publicar nada. */
    var fallaAlMostrar: Exception? = null

    override fun mostrar() {
        fallaAlMostrar?.let { throw it }
        visible = true
        llamadas += MOSTRAR
        alMostrar()
    }

    override fun quitar() {
        visible = false
        llamadas += QUITAR
    }

    companion object {
        const val MOSTRAR = "mostrar"
        const val QUITAR = "quitar"
    }
}
