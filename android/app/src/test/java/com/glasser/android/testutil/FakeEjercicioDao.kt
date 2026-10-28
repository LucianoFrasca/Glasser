package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.data.EjercicioConGrupoFila
import com.glasser.android.feature.rutinas.data.EjercicioDao
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * [EjercicioDao] en memoria con la misma semántica que las consultas de Room (subcadena literal
 * sobre `nombreBusqueda`, filtro opcional por grupo, mismo orden). Emite ante cada cambio. La
 * consulta real se prueba en `EjercicioDaoTest`, instrumentado.
 */
class FakeEjercicioDao : EjercicioDao {

    private val grupos = MutableStateFlow<List<GrupoMuscularEntity>>(emptyList())
    private val ejercicios = MutableStateFlow<List<EjercicioEntity>>(emptyList())

    /** Términos con los que se llamó a [buscar], para verificar la normalización del repositorio. */
    val terminosBuscados = mutableListOf<String>()

    fun grupos(): List<GrupoMuscularEntity> = grupos.value

    fun ejercicios(): List<EjercicioEntity> = ejercicios.value

    override fun observarGrupos(): Flow<List<GrupoMuscularEntity>> =
        grupos.map { lista -> lista.sortedBy { it.nombre.lowercase() } }

    override fun buscar(termino: String, grupoMuscularId: String?): Flow<List<EjercicioConGrupoFila>> {
        terminosBuscados += termino
        return combine(ejercicios, grupos) { listaEjercicios, listaGrupos ->
            val nombrePorGrupo = listaGrupos.associate { it.id to it.nombre }
            listaEjercicios
                .filter { termino.isEmpty() || it.nombreBusqueda.contains(termino) }
                .filter { grupoMuscularId == null || it.grupoMuscularId == grupoMuscularId }
                .sortedWith(compareBy({ it.nombreBusqueda }, { it.nombre }))
                .map { EjercicioConGrupoFila(it.id, it.nombre, it.grupoMuscularId, nombrePorGrupo.getValue(it.grupoMuscularId)) }
        }
    }

    override suspend fun ejercicio(id: String): EjercicioConGrupoFila? {
        val ejercicio = ejercicios.value.singleOrNull { it.id == id } ?: return null
        val grupo = grupos.value.single { it.id == ejercicio.grupoMuscularId }
        return EjercicioConGrupoFila(ejercicio.id, ejercicio.nombre, ejercicio.grupoMuscularId, grupo.nombre)
    }

    override suspend fun insertarGrupos(grupos: List<GrupoMuscularEntity>) {
        this.grupos.value = this.grupos.value + grupos
    }

    override suspend fun insertarEjercicios(ejercicios: List<EjercicioEntity>) {
        val idsDeGrupo = grupos.value.map { it.id }.toSet()
        // Igual que la clave foránea de Room: un ejercicio sin su grupo no entra.
        require(ejercicios.all { it.grupoMuscularId in idsDeGrupo }) { "FOREIGN KEY constraint failed" }
        this.ejercicios.value = this.ejercicios.value + ejercicios
    }

    override suspend fun borrarEjercicios() {
        ejercicios.value = emptyList()
    }

    override suspend fun borrarGrupos() {
        grupos.value = emptyList()
    }
}
