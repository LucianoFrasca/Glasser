package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.RutinaAlumnoApi
import com.glasser.android.feature.rutinas.data.RutinaDto
import retrofit2.Response

/** [RutinaAlumnoApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakeRutinaAlumnoApi : RutinaAlumnoApi {

    var alPedirVigente: suspend () -> Response<RutinaDto> = { error("vigente no configurado") }

    var pedidos = 0
        private set

    override suspend fun vigente(): Response<RutinaDto> {
        pedidos++
        return alPedirVigente()
    }
}
