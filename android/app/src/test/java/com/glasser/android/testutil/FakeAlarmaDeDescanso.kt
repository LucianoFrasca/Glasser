package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.AlarmaDeDescanso
import java.time.Instant

/** [AlarmaDeDescanso] que guarda la alarma pendiente y registra las llamadas, en orden. */
class FakeAlarmaDeDescanso : AlarmaDeDescanso {

    /** El fin programado, o `null` si no hay alarma pendiente. */
    var programadaPara: Instant? = null
        private set

    val llamadas = mutableListOf<String>()

    /** Se corre en cada llamada, antes de registrarla (para mirar el estado en ese momento). */
    var alLlamar: () -> Unit = {}

    override fun programar(finEn: Instant) {
        alLlamar()
        programadaPara = finEn
        llamadas += PROGRAMAR
    }

    override fun cancelar() {
        alLlamar()
        programadaPara = null
        llamadas += CANCELAR
    }

    companion object {
        const val PROGRAMAR = "programar"
        const val CANCELAR = "cancelar"
    }
}
