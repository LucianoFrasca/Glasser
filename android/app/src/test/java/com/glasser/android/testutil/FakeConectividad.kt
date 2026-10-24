package com.glasser.android.testutil

import com.glasser.android.feature.auth.domain.Conectividad

/** [Conectividad] que responde lo que diga [conectado]; cada test lo cambia cuando quiere. */
class FakeConectividad(var conectado: Boolean = true) : Conectividad {

    var consultas = 0
        private set

    override fun hayConexion(): Boolean {
        consultas++
        return conectado
    }
}
