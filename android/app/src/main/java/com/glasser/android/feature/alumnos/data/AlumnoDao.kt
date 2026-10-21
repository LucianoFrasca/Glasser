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

    /** Un alumno por id, o `null` si no está en local. */
    @Query("SELECT * FROM alumno WHERE id = :id")
    fun observarPorId(id: String): Flow<AlumnoEntity?>

    /** Lectura puntual, para actualizar una fila sin reemplazarla entera (p. ej. el consentimiento). */
    @Query("SELECT * FROM alumno WHERE id = :id")
    suspend fun obtenerPorId(id: String): AlumnoEntity?

    @Upsert
    suspend fun guardar(alumno: AlumnoEntity)

    @Upsert
    suspend fun guardarTodos(alumnos: List<AlumnoEntity>)

    @Query("DELETE FROM alumno WHERE coachId = :coachId")
    suspend fun borrarPorCoach(coachId: String)
}
