package com.glasser.android.testutil

import com.glasser.android.core.sync.ProgramadorSync
import java.util.concurrent.CopyOnWriteArrayList

/** [ProgramadorSync] que solo registra las llamadas, en orden. */
class FakeProgramadorSync : ProgramadorSync {

    val llamadas = CopyOnWriteArrayList<String>()

    override fun sincronizarAhora() {
        llamadas += SINCRONIZAR_AHORA
    }

    override fun programar() {
        llamadas += PROGRAMAR
    }

    override fun cancelar() {
        llamadas += CANCELAR
    }

    companion object {
        const val SINCRONIZAR_AHORA = "sincronizarAhora"
        const val PROGRAMAR = "programar"
        const val CANCELAR = "cancelar"
    }
}
