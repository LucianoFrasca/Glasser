package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.SesionActual
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** [SesionActual] en memoria, sin disco. */
class FakeSesionActual(
    coachId: String? = null,
    private var alumnoId: String? = null,
) : SesionActual {

    private val coachIdFlow = MutableStateFlow(coachId)

    override val coachId: Flow<String?> = coachIdFlow

    override suspend fun coachId(): String? = coachIdFlow.value

    override suspend fun alumnoId(): String? = alumnoId

    fun establecer(coachId: String? = null, alumnoId: String? = null) {
        coachIdFlow.value = coachId
        this.alumnoId = alumnoId
    }
}
