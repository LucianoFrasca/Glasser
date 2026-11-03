package com.glasser.android.feature.engagement.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/*
 * DAOs del engagement (Room v11, D-165). Toda consulta filtra por el alumnoId o el coachId que el repositorio
 * toma de la sesión (regla 3). Los reemplazos los arma el repositorio dentro de una transacción. Los borrados
 * del logout no filtran: todo es caché y se borra para todas las cuentas (D-168).
 */

/** Racha del alumno. */
@Dao
interface RachaDao {

    @Query("SELECT * FROM racha_alumno WHERE alumnoId = :alumnoId")
    fun observar(alumnoId: String): Flow<RachaAlumnoEntity?>

    @Upsert
    suspend fun guardar(racha: RachaAlumnoEntity)

    @Query("DELETE FROM racha_alumno")
    suspend fun borrarTodas()
}

/** Resúmenes semanales, del propio alumno o de los alumnos del coach. */
@Dao
interface ResumenSemanalDao {

    @Query("SELECT * FROM resumen_semanal WHERE alumnoId = :alumnoId AND semanaInicio = :semanaInicio")
    fun observar(alumnoId: String, semanaInicio: String): Flow<ResumenSemanalEntity?>

    /**
     * El resumen de [alumnoId] solo si está en el tablero cacheado de [coachId]: la tabla no lleva coachId, así
     * que el tablero decide qué alumnos ve el coach sin red (D-171).
     */
    @Query(
        "SELECT r.* FROM resumen_semanal AS r INNER JOIN tablero_alumno AS t ON t.alumnoId = r.alumnoId " +
            "WHERE t.coachId = :coachId AND r.alumnoId = :alumnoId AND r.semanaInicio = :semanaInicio",
    )
    fun observarDelTablero(coachId: String, alumnoId: String, semanaInicio: String): Flow<ResumenSemanalEntity?>

    /** Los alumnos con algún resumen cacheado. */
    @Query("SELECT DISTINCT alumnoId FROM resumen_semanal")
    suspend fun alumnos(): List<String>

    @Upsert
    suspend fun guardar(resumen: ResumenSemanalEntity)

    @Query("DELETE FROM resumen_semanal WHERE alumnoId = :alumnoId AND semanaInicio = :semanaInicio")
    suspend fun borrar(alumnoId: String, semanaInicio: String)

    @Query("DELETE FROM resumen_semanal WHERE alumnoId = :alumnoId")
    suspend fun borrarDelAlumno(alumnoId: String)

    @Query("DELETE FROM resumen_semanal")
    suspend fun borrarTodos()
}

/** Tablero del coach y alertas de sus alumnos. */
@Dao
interface TableroDao {

    /** El tablero de [coachId] con sus filas y alertas, o `null` si nunca se bajó. */
    @Transaction
    @Query("SELECT * FROM tablero_coach WHERE coachId = :coachId")
    fun observarTablero(coachId: String): Flow<TableroConAlumnosFila?>

    @Upsert
    suspend fun guardarMarcaDelTablero(marca: TableroCoachEntity)

    @Insert
    suspend fun insertarFilasDelTablero(filas: List<TableroAlumnoEntity>)

    @Insert
    suspend fun insertarAlertasDelTablero(alertas: List<TableroAlertaEntity>)

    @Query("DELETE FROM tablero_alumno WHERE coachId = :coachId")
    suspend fun borrarFilasDelTablero(coachId: String)

    @Query("DELETE FROM tablero_alerta WHERE coachId = :coachId")
    suspend fun borrarAlertasDelTablero(coachId: String)

    /** Los alumnos de los que [coachId] tiene algo cacheado: una fila del tablero o sus alertas. */
    @Query(
        "SELECT alumnoId FROM tablero_alumno WHERE coachId = :coachId " +
            "UNION SELECT alumnoId FROM alertas_descargadas WHERE coachId = :coachId " +
            "UNION SELECT alumnoId FROM alerta_alumno WHERE coachId = :coachId",
    )
    suspend fun alumnosConCache(coachId: String): List<String>

    /** Saca del tablero una alerta que ya no está abierta. */
    @Query("DELETE FROM tablero_alerta WHERE coachId = :coachId AND id = :alertaId")
    suspend fun quitarAlertaDelTablero(coachId: String, alertaId: String)

    /** Las alertas de [alumnoId] para [coachId], o `null` si nunca se bajaron. */
    @Transaction
    @Query("SELECT * FROM alertas_descargadas WHERE coachId = :coachId AND alumnoId = :alumnoId")
    fun observarAlertas(coachId: String, alumnoId: String): Flow<AlertasDescargadasFila?>

    @Upsert
    suspend fun guardarMarcaDeAlertas(marca: AlertasDescargadasEntity)

    @Insert
    suspend fun insertarAlertas(alertas: List<AlertaAlumnoEntity>)

    @Query("DELETE FROM alerta_alumno WHERE coachId = :coachId AND alumnoId = :alumnoId")
    suspend fun borrarAlertas(coachId: String, alumnoId: String)

    @Query("DELETE FROM alertas_descargadas WHERE coachId = :coachId AND alumnoId = :alumnoId")
    suspend fun borrarMarcaDeAlertas(coachId: String, alumnoId: String)

    /** Anota en la lista de alertas lo que respondió el backend al marcarla vista. Devuelve 0 si no estaba. */
    @Query(
        "UPDATE alerta_alumno SET estado = :estado, vistaEnMillis = :vistaEnMillis " +
            "WHERE coachId = :coachId AND alumnoId = :alumnoId AND id = :alertaId",
    )
    suspend fun anotarVista(coachId: String, alumnoId: String, alertaId: String, estado: String, vistaEnMillis: Long?): Int

    @Query("DELETE FROM tablero_alerta")
    suspend fun borrarTodasLasAlertasDelTablero()

    @Query("DELETE FROM tablero_alumno")
    suspend fun borrarTodasLasFilasDelTablero()

    @Query("DELETE FROM tablero_coach")
    suspend fun borrarTodasLasMarcasDelTablero()

    @Query("DELETE FROM alerta_alumno")
    suspend fun borrarTodasLasAlertas()

    @Query("DELETE FROM alertas_descargadas")
    suspend fun borrarTodasLasMarcasDeAlertas()
}
