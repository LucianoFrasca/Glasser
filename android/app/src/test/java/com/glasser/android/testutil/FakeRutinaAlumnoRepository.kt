package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
import com.glasser.android.feature.rutinas.domain.Rutina
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [RutinaAlumnoRepository] en memoria para tests de ViewModels. [observar] emite lo que el test
 * ponga con [ponerRutina]; [sincronizar] responde con [alSincronizar] (por defecto, éxito).
 */
class FakeRutinaAlumnoRepository : RutinaAlumnoRepository {

    private val rutina = MutableStateFlow<Rutina?>(null)

    var alSincronizar: suspend () -> Result<Unit> = { Result.success(Unit) }

    /** Cuántas veces se llamó a [sincronizar]. */
    var sincronizaciones = 0
        private set

    fun ponerRutina(nueva: Rutina?) {
        rutina.value = nueva
    }

    override fun observar(): Flow<Rutina?> = rutina

    override suspend fun sincronizar(): Result<Unit> {
        sincronizaciones++
        return alSincronizar()
    }
}
