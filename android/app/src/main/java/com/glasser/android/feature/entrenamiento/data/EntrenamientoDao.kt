package com.glasser.android.feature.entrenamiento.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Sesiones y series del alumno (D-76). Todas las consultas filtran por el [alumnoId] que recibe el
 * repositorio de la sesión actual, nunca por uno que venga de la pantalla (regla 3). Las únicas que
 * no filtran son las de la limpieza del logout, que corre sin sesión y aplica la misma regla a todas
 * las cuentas del dispositivo.
 */
@Dao
interface EntrenamientoDao {

    @Insert
    suspend fun insertarEntrenamiento(entrenamiento: EntrenamientoEntity)

    @Insert
    suspend fun insertarSerie(serie: SerieEntity)

    /** La sesión en curso del alumno [alumnoId], o `null`. Emite de nuevo ante cualquier cambio de la tabla. */
    @Query("SELECT * FROM entrenamiento WHERE alumnoId = :alumnoId AND estado = 'EN_CURSO' ORDER BY iniciadoEn DESC LIMIT 1")
    fun observarEnCurso(alumnoId: String): Flow<EntrenamientoEntity?>

    /** Lo mismo que [observarEnCurso], leído una vez (para usar dentro de una transacción). */
    @Query("SELECT * FROM entrenamiento WHERE alumnoId = :alumnoId AND estado = 'EN_CURSO' ORDER BY iniciadoEn DESC LIMIT 1")
    suspend fun enCurso(alumnoId: String): EntrenamientoEntity?

    /** La sesión [id] del alumno [alumnoId], en curso o finalizada, o `null` si no existe o es de otro alumno. */
    @Query("SELECT * FROM entrenamiento WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun entrenamiento(id: String, alumnoId: String): EntrenamientoEntity?

    /** Lo mismo que [entrenamiento], como flujo: emite de nuevo ante cualquier cambio de la tabla. */
    @Query("SELECT * FROM entrenamiento WHERE id = :id AND alumnoId = :alumnoId")
    fun observarPorId(id: String, alumnoId: String): Flow<EntrenamientoEntity?>

    /** La serie [id] del alumno [alumnoId], o `null` si no existe o es de otro alumno. */
    @Query("SELECT * FROM serie WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun serie(id: String, alumnoId: String): SerieEntity?

    /**
     * Series de la sesión [entrenamientoId] en orden, cada una con su estado de envío (ver
     * [SerieConEnvioFila]). Si una serie tuviera más de una fila en la cola, gana ERROR. Emite de nuevo
     * ante cambios en `serie` o en `outbox`.
     */
    @Query(
        "SELECT serie.*, (SELECT outbox.estado FROM outbox WHERE outbox.alumnoId = serie.alumnoId " +
            "AND outbox.entidadId = serie.id ORDER BY outbox.estado = 'ERROR' DESC LIMIT 1) AS estadoEnvio " +
            "FROM serie WHERE serie.entrenamientoId = :entrenamientoId AND serie.alumnoId = :alumnoId " +
            "ORDER BY serie.orden",
    )
    fun observarSeriesConEnvio(entrenamientoId: String, alumnoId: String): Flow<List<SerieConEnvioFila>>

    /** Lo mismo que [observarSeriesConEnvio], leído una vez (para usar dentro de una transacción). */
    @Query(
        "SELECT serie.*, (SELECT outbox.estado FROM outbox WHERE outbox.alumnoId = serie.alumnoId " +
            "AND outbox.entidadId = serie.id ORDER BY outbox.estado = 'ERROR' DESC LIMIT 1) AS estadoEnvio " +
            "FROM serie WHERE serie.entrenamientoId = :entrenamientoId AND serie.alumnoId = :alumnoId " +
            "ORDER BY serie.orden",
    )
    suspend fun seriesConEnvio(entrenamientoId: String, alumnoId: String): List<SerieConEnvioFila>

    /** El mayor `orden` de la sesión, o `null` si todavía no tiene series. */
    @Query("SELECT MAX(orden) FROM serie WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId")
    suspend fun maximoOrden(entrenamientoId: String, alumnoId: String): Int?

    /** Cuándo se registró la última serie de la sesión, en epoch millis, o `null` si no tiene series. */
    @Query("SELECT MAX(realizadaEn) FROM serie WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId")
    suspend fun ultimaSerieEn(entrenamientoId: String, alumnoId: String): Long?

    /**
     * Pasa la sesión a FINALIZADO solo si sigue EN_CURSO. Devuelve las filas afectadas: 0 si no existe,
     * es de otro alumno o ya estaba finalizada.
     */
    @Query(
        "UPDATE entrenamiento SET estado = 'FINALIZADO', finalizadoEn = :finalizadoEnMillis " +
            "WHERE id = :id AND alumnoId = :alumnoId AND estado = 'EN_CURSO'",
    )
    suspend fun finalizar(id: String, alumnoId: String, finalizadoEnMillis: Long): Int

    /** Borra la serie [id] del alumno [alumnoId]. Devuelve las filas borradas. */
    @Query("DELETE FROM serie WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun borrarSerie(id: String, alumnoId: String): Int

    @Insert
    suspend fun insertarEjercicioDeSesion(ejercicio: EjercicioDeSesionEntity)

    /**
     * Reemplazos y extras de la sesión [entrenamientoId] del alumno [alumnoId] (D-96), por orden. Emite de nuevo
     * ante cualquier cambio de la tabla.
     */
    @Query(
        "SELECT * FROM ejercicio_de_sesion WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId " +
            "ORDER BY orden, id",
    )
    fun observarEjerciciosDeSesion(entrenamientoId: String, alumnoId: String): Flow<List<EjercicioDeSesionEntity>>

    /** Lo mismo que [observarEjerciciosDeSesion], leído una vez (para usar dentro de una transacción). */
    @Query(
        "SELECT * FROM ejercicio_de_sesion WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId " +
            "ORDER BY orden, id",
    )
    suspend fun ejerciciosDeSesion(entrenamientoId: String, alumnoId: String): List<EjercicioDeSesionEntity>

    /** Borra el reemplazo del planificado [ejercicioRutinaId] en la sesión. Devuelve las filas borradas. */
    @Query(
        "DELETE FROM ejercicio_de_sesion WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId " +
            "AND ejercicioRutinaId = :ejercicioRutinaId",
    )
    suspend fun borrarReemplazo(entrenamientoId: String, alumnoId: String, ejercicioRutinaId: String): Int

    /**
     * Borra el extra del ejercicio del catálogo [ejercicioId] en la sesión solo si no le queda ninguna serie (D-100):
     * un extra existe con su primera serie. Las series de un extra no llevan planificado y se reconocen por el
     * ejercicio. Devuelve las filas borradas.
     */
    @Query(
        "DELETE FROM ejercicio_de_sesion WHERE entrenamientoId = :entrenamientoId AND alumnoId = :alumnoId " +
            "AND ejercicioId = :ejercicioId AND ejercicioRutinaId IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM serie WHERE serie.entrenamientoId = :entrenamientoId " +
            "AND serie.alumnoId = :alumnoId AND serie.ejercicioId = :ejercicioId AND serie.ejercicioRutinaId IS NULL)",
    )
    suspend fun borrarExtraSinSeries(entrenamientoId: String, alumnoId: String, ejercicioId: String): Int

    /** `diaOrden` del último entrenamiento finalizado del alumno, para "Te toca"; `null` si no hay. */
    @Query(
        "SELECT diaOrden FROM entrenamiento WHERE alumnoId = :alumnoId AND estado = 'FINALIZADO' " +
            "ORDER BY finalizadoEn DESC, iniciadoEn DESC LIMIT 1",
    )
    fun observarDiaOrdenDelUltimoFinalizado(alumnoId: String): Flow<Int?>

    /**
     * Para "La última vez": por cada ejercicio de [ejercicioIds], las series de la última sesión
     * finalizada del alumno que lo incluye (la de `iniciadoEn` más reciente), ordenadas por ejercicio y
     * orden. Un ejercicio que nunca hizo no aparece. La sesión en curso no cuenta.
     */
    @Query(
        "SELECT s.entrenamientoId AS entrenamientoId, s.ejercicioId AS ejercicioId, s.orden AS orden, " +
            "s.pesoCentesimasKg AS pesoCentesimasKg, s.repeticiones AS repeticiones, s.rir AS rir, " +
            "e.iniciadoEn AS sesionIniciadaEnMillis " +
            "FROM serie s INNER JOIN entrenamiento e ON e.id = s.entrenamientoId " +
            "WHERE s.alumnoId = :alumnoId AND e.alumnoId = :alumnoId AND e.estado = 'FINALIZADO' " +
            "AND s.ejercicioId IN (:ejercicioIds) " +
            "AND e.id = (SELECT e2.id FROM entrenamiento e2 INNER JOIN serie s2 ON s2.entrenamientoId = e2.id " +
            "WHERE e2.alumnoId = :alumnoId AND e2.estado = 'FINALIZADO' AND s2.ejercicioId = s.ejercicioId " +
            "ORDER BY e2.iniciadoEn DESC, e2.id DESC LIMIT 1) " +
            "ORDER BY s.ejercicioId, s.orden",
    )
    fun observarUltimaVez(alumnoId: String, ejercicioIds: List<String>): Flow<List<SerieAnteriorFila>>

    /**
     * Logout (D-76): borra las series de las sesiones FINALIZADAS que no tienen ninguna fila en la cola,
     * ni de la sesión ni de alguna de sus series, en cualquier estado. Va antes de
     * [borrarSesionesFinalizadasEnviadas], por la clave foránea sin cascada.
     */
    @Query(
        "DELETE FROM serie WHERE entrenamientoId IN (SELECT e.id FROM entrenamiento e " +
            "WHERE e.estado = 'FINALIZADO' " +
            "AND NOT EXISTS (SELECT 1 FROM outbox o WHERE o.entidadId = e.id) " +
            "AND NOT EXISTS (SELECT 1 FROM serie s INNER JOIN outbox o ON o.entidadId = s.id " +
            "WHERE s.entrenamientoId = e.id))",
    )
    suspend fun borrarSeriesDeSesionesFinalizadasEnviadas()

    /**
     * Logout (D-96): borra los reemplazos y extras de las sesiones que borra [borrarSesionesFinalizadasEnviadas],
     * con la misma condición. Corre entre las dos: después de borrar las series y antes que las sesiones, por la
     * clave foránea sin cascada.
     */
    @Query(
        "DELETE FROM ejercicio_de_sesion WHERE entrenamientoId IN (SELECT e.id FROM entrenamiento e " +
            "WHERE e.estado = 'FINALIZADO' " +
            "AND NOT EXISTS (SELECT 1 FROM outbox o WHERE o.entidadId = e.id) " +
            "AND NOT EXISTS (SELECT 1 FROM serie s WHERE s.entrenamientoId = e.id))",
    )
    suspend fun borrarEjerciciosDeSesionesFinalizadasEnviadas()

    /**
     * Logout (D-76): borra las sesiones FINALIZADAS sin filas en la cola y sin series. Corre después de
     * [borrarSeriesDeSesionesFinalizadasEnviadas] y [borrarEjerciciosDeSesionesFinalizadasEnviadas], así una
     * sesión que conserva alguna serie (porque esa serie tiene fila en la cola) también se conserva.
     */
    @Query(
        "DELETE FROM entrenamiento WHERE estado = 'FINALIZADO' " +
            "AND NOT EXISTS (SELECT 1 FROM outbox WHERE outbox.entidadId = entrenamiento.id) " +
            "AND NOT EXISTS (SELECT 1 FROM serie WHERE serie.entrenamientoId = entrenamiento.id)",
    )
    suspend fun borrarSesionesFinalizadasEnviadas()

    /**
     * Eliminar la cuenta (RNF-29): borra las series del alumno [alumnoId], también las de la sesión en curso, que el
     * logout conserva (D-76). Va antes de [borrarEntrenamientosDelAlumno], por la clave foránea sin cascada.
     */
    @Query("DELETE FROM serie WHERE alumnoId = :alumnoId")
    suspend fun borrarSeriesDelAlumno(alumnoId: String)

    /** Eliminar la cuenta (RNF-29): los reemplazos y extras del alumno [alumnoId]. Antes de borrar sus sesiones. */
    @Query("DELETE FROM ejercicio_de_sesion WHERE alumnoId = :alumnoId")
    suspend fun borrarEjerciciosDeSesionDelAlumno(alumnoId: String)

    /**
     * Eliminar la cuenta (RNF-29): todas las sesiones del alumno [alumnoId], en curso o finalizadas. Corre después de
     * borrar sus series, sus reemplazos y extras, y el descanso, por las claves foráneas sin cascada.
     */
    @Query("DELETE FROM entrenamiento WHERE alumnoId = :alumnoId")
    suspend fun borrarEntrenamientosDelAlumno(alumnoId: String)
}
