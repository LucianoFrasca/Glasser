package com.glasser.android.feature.entrenamiento.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Descanso de la sesión en curso (D-83). Todas las consultas filtran por el [alumnoId] que el
 * repositorio toma de la sesión (regla 3); la única que no, [borrarTodos], es la del logout.
 */
@Dao
interface DescansoDao {

    /** Guarda el descanso de la sesión, reemplazando el anterior de esa misma sesión. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(descanso: DescansoEntity)

    /**
     * El descanso del alumno, solo si su sesión sigue en curso, o `null`. Emite ante cambios en
     * `descanso` o en `entrenamiento`.
     */
    @Query(
        "SELECT d.* FROM descanso d INNER JOIN entrenamiento e ON e.id = d.entrenamientoId " +
            "WHERE d.alumnoId = :alumnoId AND e.alumnoId = :alumnoId AND e.estado = 'EN_CURSO' LIMIT 1",
    )
    fun observar(alumnoId: String): Flow<DescansoEntity?>

    /** Lo mismo que [observar], leído una vez. */
    @Query(
        "SELECT d.* FROM descanso d INNER JOIN entrenamiento e ON e.id = d.entrenamientoId " +
            "WHERE d.alumnoId = :alumnoId AND e.alumnoId = :alumnoId AND e.estado = 'EN_CURSO' LIMIT 1",
    )
    suspend fun actual(alumnoId: String): DescansoEntity?

    /**
     * Marca como avisado el descanso del alumno solo si ya terminó en [ahoraMillis] y no estaba avisado.
     * Devuelve las filas que cambió: con 1, quien llama da el aviso; con 0, ya lo dio otro, todavía no
     * terminó o no hay descanso. Es una sola sentencia, así el aviso no se da dos veces.
     */
    @Query("UPDATE descanso SET avisado = 1 WHERE alumnoId = :alumnoId AND avisado = 0 AND finEn <= :ahoraMillis")
    suspend fun marcarAvisado(alumnoId: String, ahoraMillis: Long): Int

    /** Borra el descanso del alumno (omitir, serie siguiente, finalizar). Devuelve las filas borradas. */
    @Query("DELETE FROM descanso WHERE alumnoId = :alumnoId")
    suspend fun borrar(alumnoId: String): Int

    /** Borra el descanso que abrió la serie [serieId] del alumno (deshacer). Devuelve las filas borradas. */
    @Query("DELETE FROM descanso WHERE serieId = :serieId AND alumnoId = :alumnoId")
    suspend fun borrarDeSerie(serieId: String, alumnoId: String): Int

    /** Logout (D-83): vacía la tabla, de todas las cuentas. Va antes de borrar sesiones, por la clave foránea. */
    @Query("DELETE FROM descanso")
    suspend fun borrarTodos()
}
