package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.ConsentimientoLocalDao
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [ConsentimientoLocalDao] en memoria, con la misma regla que la consulta real: una fila existente no se
 * pisa. Las consultas reales se prueban en `ConsentimientoLocalDaoTest`.
 */
class FakeConsentimientoLocalDao : ConsentimientoLocalDao {

    private val filas = MutableStateFlow<Map<String, ConsentimientoLocalEntity>>(emptyMap())

    fun contenido(): List<ConsentimientoLocalEntity> = filas.value.values.toList()

    override suspend fun insertarSiNoExiste(fila: ConsentimientoLocalEntity) {
        if (fila.alumnoId !in filas.value) filas.value = filas.value + (fila.alumnoId to fila)
    }

    override fun observarAceptado(alumnoId: String): Flow<Boolean> = filas.map { alumnoId in it }

    override suspend fun borrar(alumnoId: String) {
        filas.value = filas.value - alumnoId
    }
}
