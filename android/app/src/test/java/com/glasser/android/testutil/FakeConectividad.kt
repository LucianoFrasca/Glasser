package com.glasser.android.testutil

import com.glasser.android.feature.auth.domain.Conectividad
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [Conectividad] que responde lo que diga [conectado]; cada test lo cambia cuando quiere y, si alguien la
 * está observando, le llega el cambio.
 */
class FakeConectividad(conectado: Boolean = true) : Conectividad {

    private val estado = MutableStateFlow(conectado)

    var conectado: Boolean
        get() = estado.value
        set(valor) {
            estado.value = valor
        }

    var consultas = 0
        private set

    override fun hayConexion(): Boolean {
        consultas++
        return conectado
    }

    override fun observarConexion(): Flow<Boolean> = estado
}
