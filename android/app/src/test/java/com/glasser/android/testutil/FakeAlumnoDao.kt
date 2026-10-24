package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** [AlumnoDao] en memoria. Emite ante cada cambio, como lo haría Room. */
class FakeAlumnoDao : AlumnoDao {

    private val filas = MutableStateFlow<Map<String, AlumnoEntity>>(emptyMap())

    fun contenido(): List<AlumnoEntity> = filas.value.values.toList()

    override fun observarPorCoach(coachId: String): Flow<List<AlumnoEntity>> = filas.map { mapa ->
        mapa.values.filter { it.coachId == coachId }.sortedBy { it.nombre.lowercase() }
    }

    override fun observarPorId(id: String, coachId: String): Flow<AlumnoEntity?> =
        filas.map { mapa -> mapa[id]?.takeIf { it.coachId == coachId } }

    override suspend fun guardar(alumno: AlumnoEntity) {
        filas.value = filas.value + (alumno.id to alumno)
    }

    override suspend fun guardarTodos(alumnos: List<AlumnoEntity>) {
        filas.value = filas.value + alumnos.associateBy { it.id }
    }

    override suspend fun borrarPorCoach(coachId: String) {
        filas.value = filas.value.filterValues { it.coachId != coachId }
    }

    override suspend fun borrarTodos() {
        filas.value = emptyMap()
    }
}
