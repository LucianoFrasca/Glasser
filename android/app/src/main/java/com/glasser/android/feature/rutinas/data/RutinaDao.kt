package com.glasser.android.feature.rutinas.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Copia local de la rutina vigente por alumno. Se escribe siempre como reemplazo completo de un
 * alumno: el repositorio borra y vuelve a insertar dentro de una transacción (D-47).
 */
@Dao
interface RutinaDao {

    /**
     * Rutina vigente del alumno [alumnoId], solo si la trajo el coach [coachId] (aislamiento entre
     * sesiones del mismo dispositivo). Emite de nuevo ante cualquier cambio en las tres tablas.
     */
    @Transaction
    @Query("SELECT * FROM rutina_vigente WHERE alumnoId = :alumnoId AND coachId = :coachId")
    fun observar(alumnoId: String, coachId: String): Flow<RutinaVigenteFila?>

    /**
     * Rutina vigente que trajo el propio alumno [alumnoId] (`coachId` nulo, D-58). Emite de nuevo ante
     * cualquier cambio en las tres tablas.
     */
    @Transaction
    @Query("SELECT * FROM rutina_vigente WHERE alumnoId = :alumnoId AND coachId IS NULL")
    fun observarPropia(alumnoId: String): Flow<RutinaVigenteFila?>

    /** Lo mismo que [observarPropia], leído una vez (para copiar el día dentro de la transacción que inicia una sesión). */
    @Transaction
    @Query("SELECT * FROM rutina_vigente WHERE alumnoId = :alumnoId AND coachId IS NULL")
    suspend fun propia(alumnoId: String): RutinaVigenteFila?

    @Insert
    suspend fun insertarRutina(rutina: RutinaVigenteEntity)

    @Insert
    suspend fun insertarDias(dias: List<DiaRutinaVigenteEntity>)

    @Insert
    suspend fun insertarEjercicios(ejercicios: List<EjercicioRutinaVigenteEntity>)

    /** Se borra antes que [borrarDias]: `ejercicio_rutina_vigente` referencia al día. */
    @Query("DELETE FROM ejercicio_rutina_vigente WHERE alumnoId = :alumnoId")
    suspend fun borrarEjercicios(alumnoId: String)

    /** Se borra antes que [borrarRutina]: `dia_rutina_vigente` referencia a la rutina. */
    @Query("DELETE FROM dia_rutina_vigente WHERE alumnoId = :alumnoId")
    suspend fun borrarDias(alumnoId: String)

    @Query("DELETE FROM rutina_vigente WHERE alumnoId = :alumnoId")
    suspend fun borrarRutina(alumnoId: String)

    /** Vacía la caché de todos los alumnos (logout, D-57). Se llama en una transacción, antes de [borrarTodosLosDias]. */
    @Query("DELETE FROM ejercicio_rutina_vigente")
    suspend fun borrarTodosLosEjercicios()

    @Query("DELETE FROM dia_rutina_vigente")
    suspend fun borrarTodosLosDias()

    @Query("DELETE FROM rutina_vigente")
    suspend fun borrarTodasLasRutinas()
}
