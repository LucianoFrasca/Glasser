package com.glasser.android.testutil

import com.glasser.android.core.sync.ProgramadorSync
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/** [ProgramadorSync] que solo registra las llamadas, en orden. */
class FakeProgramadorSync : ProgramadorSync {

    val llamadas = CopyOnWriteArrayList<String>()

    /** Las esperas que recibió [sincronizarEn], en orden. */
    val esperas = CopyOnWriteArrayList<Duration>()

    /** Se corre en cada llamada, antes de registrarla (para mirar el estado en ese momento). */
    var alLlamar: () -> Unit = {}

    override fun sincronizarAhora() {
        alLlamar()
        llamadas += SINCRONIZAR_AHORA
    }

    override fun sincronizarEn(espera: Duration) {
        alLlamar()
        llamadas += SINCRONIZAR_EN
        esperas += espera
    }

    override fun programar() {
        alLlamar()
        llamadas += PROGRAMAR
    }

    override fun cancelar() {
        alLlamar()
        llamadas += CANCELAR
    }

    companion object {
        const val SINCRONIZAR_AHORA = "sincronizarAhora"
        const val SINCRONIZAR_EN = "sincronizarEn"
        const val PROGRAMAR = "programar"
        const val CANCELAR = "cancelar"
    }
}
