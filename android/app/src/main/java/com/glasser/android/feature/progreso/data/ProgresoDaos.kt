package com.glasser.android.feature.progreso.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/*
 * DAOs del progreso (Room v10, D-128). Toda consulta filtra por el alumnoId que el repositorio toma de la
 * sesión (regla 3). "Tiene fila en la cola" es cualquier fila de outbox del mismo alumno con ese `entidadId`,
 * en cualquier estado. Los borrados del logout no filtran por alumno: la regla es la misma para todas las
 * cuentas del dispositivo (D-57, D-134).
 */

/** Pesos del alumno. */
@Dao
interface RegistroPesoDao {

    /**
     * Los pesos de [alumnoId] con el estado de su fila en la cola; si hubiera dos, gana `ERROR` (como las
     * series, D-76). Emite de nuevo ante cambios de los pesos o de la cola.
     */
    @Query(
        "SELECT registro_peso.*, (SELECT outbox.estado FROM outbox WHERE outbox.alumnoId = registro_peso.alumnoId " +
            "AND outbox.entidadId = registro_peso.id ORDER BY outbox.estado = 'ERROR' DESC LIMIT 1) AS estadoEnvio " +
            "FROM registro_peso WHERE registro_peso.alumnoId = :alumnoId ORDER BY registro_peso.fecha DESC",
    )
    fun observar(alumnoId: String): Flow<List<RegistroPesoConEnvioFila>>

    @Query("SELECT * FROM registro_peso WHERE alumnoId = :alumnoId AND fecha = :fecha")
    suspend fun delDia(alumnoId: String, fecha: String): RegistroPesoEntity?

    /** Las fechas de [alumnoId] que tienen peso en el celular. */
    @Query("SELECT fecha FROM registro_peso WHERE alumnoId = :alumnoId")
    suspend fun fechas(alumnoId: String): List<String>

    @Insert
    suspend fun insertar(pesos: List<RegistroPesoEntity>)

    @Query("DELETE FROM registro_peso WHERE alumnoId = :alumnoId AND fecha = :fecha")
    suspend fun borrarDelDia(alumnoId: String, fecha: String)

    /**
     * Refresco (D-133): borra los pesos de [alumnoId] entre [desde] y [hasta] (ISO, inclusive) que no tienen
     * fila en la cola. Los que sí tienen no se pisan: todavía no llegaron al backend o los rechazó.
     */
    @Query(
        "DELETE FROM registro_peso WHERE alumnoId = :alumnoId AND fecha BETWEEN :desde AND :hasta " +
            "AND NOT EXISTS (SELECT 1 FROM outbox o WHERE o.alumnoId = registro_peso.alumnoId AND o.entidadId = registro_peso.id)",
    )
    suspend fun borrarEnviadosDelRango(alumnoId: String, desde: String, hasta: String)

    /** Logout (D-134): borra los pesos sin fila en la cola, de todas las cuentas. */
    @Query(
        "DELETE FROM registro_peso WHERE NOT EXISTS (SELECT 1 FROM outbox o " +
            "WHERE o.alumnoId = registro_peso.alumnoId AND o.entidadId = registro_peso.id)",
    )
    suspend fun borrarEnviados()
}

/** Fotos del alumno. */
@Dao
interface FotoProgresoDao {

    /**
     * Las fotos de [alumnoId] de la fecha más reciente a la más vieja (y del mismo día, la última creada
     * primero), con el estado de su fila en la cola; si hubiera dos, gana `ERROR`.
     */
    @Query(
        "SELECT foto_progreso.*, (SELECT outbox.estado FROM outbox WHERE outbox.alumnoId = foto_progreso.alumnoId " +
            "AND outbox.entidadId = foto_progreso.id ORDER BY outbox.estado = 'ERROR' DESC LIMIT 1) AS estadoEnvio " +
            "FROM foto_progreso WHERE foto_progreso.alumnoId = :alumnoId " +
            "ORDER BY foto_progreso.fecha DESC, foto_progreso.creadoEnMillis DESC, foto_progreso.id",
    )
    fun observar(alumnoId: String): Flow<List<FotoProgresoConEnvioFila>>

    @Query("SELECT * FROM foto_progreso WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun foto(id: String, alumnoId: String): FotoProgresoEntity?

    @Query("SELECT COUNT(*) FROM foto_progreso WHERE alumnoId = :alumnoId")
    suspend fun contar(alumnoId: String): Int

    /** Los ids de las fotos de [alumnoId] en el celular. */
    @Query("SELECT id FROM foto_progreso WHERE alumnoId = :alumnoId")
    suspend fun ids(alumnoId: String): List<String>

    /** Las fotos de [alumnoId] sin fila en la cola: las que ya están en el backend. */
    @Query(
        "SELECT * FROM foto_progreso WHERE alumnoId = :alumnoId AND NOT EXISTS (SELECT 1 FROM outbox o " +
            "WHERE o.alumnoId = foto_progreso.alumnoId AND o.entidadId = foto_progreso.id)",
    )
    suspend fun subidas(alumnoId: String): List<FotoProgresoEntity>

    @Insert
    suspend fun insertar(fotos: List<FotoProgresoEntity>)

    /** Anota que el archivo de la foto ya está en el celular. Devuelve 0 si la foto ya no existe. */
    @Query("UPDATE foto_progreso SET bytesLocal = :bytes WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun anotarArchivo(id: String, alumnoId: String, bytes: Long): Int

    @Query("DELETE FROM foto_progreso WHERE alumnoId = :alumnoId AND id IN (:ids)")
    suspend fun borrar(alumnoId: String, ids: List<String>)

    /** Logout (D-134): borra las fotos sin fila en la cola, de todas las cuentas. */
    @Query(
        "DELETE FROM foto_progreso WHERE NOT EXISTS (SELECT 1 FROM outbox o " +
            "WHERE o.alumnoId = foto_progreso.alumnoId AND o.entidadId = foto_progreso.id)",
    )
    suspend fun borrarSubidas()

    /** Los ids de todas las fotos que quedan, de todas las cuentas: sus archivos no se borran (D-134). */
    @Query("SELECT id FROM foto_progreso")
    suspend fun todosLosIds(): List<String>
}
