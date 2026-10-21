package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxDao
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxEntity
import java.util.concurrent.CopyOnWriteArrayList

/** [ConsentimientoOutboxDao] en memoria. */
class FakeConsentimientoOutboxDao : ConsentimientoOutboxDao {

    val filas = CopyOnWriteArrayList<ConsentimientoOutboxEntity>()

    override suspend fun insertar(fila: ConsentimientoOutboxEntity) {
        filas += fila
    }

    override suspend fun borrarPorId(id: String) {
        filas.removeAll { it.id == id }
    }
}
