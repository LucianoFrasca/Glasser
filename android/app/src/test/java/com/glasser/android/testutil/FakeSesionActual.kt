package com.glasser.android.testutil

import com.glasser.android.core.datastore.SesionActual
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** [SesionActual] en memoria, sin disco. */
class FakeSesionActual(
    coachId: String? = null,
    alumnoId: String? = null,
) : SesionActual {

    private val coachIdFlow = MutableStateFlow(coachId)
    private val alumnoIdFlow = MutableStateFlow(alumnoId)

    override val coachId: Flow<String?> = coachIdFlow

    override val alumnoId: Flow<String?> = alumnoIdFlow

    override suspend fun coachId(): String? = coachIdFlow.value

    override suspend fun alumnoId(): String? = alumnoIdFlow.value

    fun establecer(coachId: String? = null, alumnoId: String? = null) {
        coachIdFlow.value = coachId
        alumnoIdFlow.value = alumnoId
    }
}
