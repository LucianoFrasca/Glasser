package com.glasser.android.feature.alumnos.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AlumnoDao {

    /** Alumnos del coach, ordenados por nombre. Emite de nuevo ante cualquier cambio en la tabla. */
    @Query("SELECT * FROM alumno WHERE coachId = :coachId ORDER BY nombre COLLATE NOCASE")
    fun observarPorCoach(coachId: String): Flow<List<AlumnoEntity>>

    /** Un alumno por id si es del coach [coachId], o `null` si no está en local o es de otro coach. */
    @Query("SELECT * FROM alumno WHERE id = :id AND coachId = :coachId")
    fun observarPorId(id: String, coachId: String): Flow<AlumnoEntity?>

    @Upsert
    suspend fun guardar(alumno: AlumnoEntity)

    @Upsert
    suspend fun guardarTodos(alumnos: List<AlumnoEntity>)

    @Query("DELETE FROM alumno WHERE coachId = :coachId")
    suspend fun borrarPorCoach(coachId: String)

    /** Vacía la tabla (logout, D-57). */
    @Query("DELETE FROM alumno")
    suspend fun borrarTodos()
}
