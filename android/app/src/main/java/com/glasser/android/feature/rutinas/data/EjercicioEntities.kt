package com.glasser.android.feature.rutinas.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Copia local del catálogo de grupos musculares. La lee la UI (CLAUDE.md, regla 1); la red solo la
 * reemplaza. Es igual para todos los usuarios, así que no se guarda dueño (D-30).
 */
@Entity(tableName = "grupo_muscular")
data class GrupoMuscularEntity(
    @PrimaryKey val id: String,
    val nombre: String,
)

/**
 * Copia local del catálogo de ejercicios. [nombreBusqueda] es [nombre] normalizado con
 * [normalizarBusqueda] (minúsculas y sin acentos, la regla de D-31): se calcula en el mapper al
 * guardar y es la columna contra la que busca el DAO, porque SQLite no ignora acentos.
 */
@Entity(
    tableName = "ejercicio",
    foreignKeys = [
        ForeignKey(
            entity = GrupoMuscularEntity::class,
            parentColumns = ["id"],
            childColumns = ["grupoMuscularId"],
        ),
    ],
    indices = [Index("grupoMuscularId")],
)
data class EjercicioEntity(
    @PrimaryKey val id: String,
    val nombre: String,
    val nombreBusqueda: String,
    val grupoMuscularId: String,
)

/** Fila de la consulta que une el ejercicio con el nombre de su grupo. No es una tabla. */
data class EjercicioConGrupoFila(
    val id: String,
    val nombre: String,
    val grupoMuscularId: String,
    val grupoMuscularNombre: String,
)
