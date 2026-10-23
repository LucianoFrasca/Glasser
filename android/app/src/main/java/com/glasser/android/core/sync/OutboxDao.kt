package com.glasser.android.core.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {

    @Insert
    suspend fun insertar(fila: OutboxEntity)

    /** La fila pendiente más vieja (FIFO por `seq`) del alumno [alumnoId], o `null` si no hay. */
    @Query("SELECT * FROM outbox WHERE alumnoId = :alumnoId AND estado = 'PENDIENTE' ORDER BY seq LIMIT 1")
    suspend fun primeraPendiente(alumnoId: String): OutboxEntity?

    @Query("DELETE FROM outbox WHERE seq = :seq")
    suspend fun borrar(seq: Long)

    /** Suma un intento fallido y guarda el motivo; la fila sigue en su estado actual. */
    @Query("UPDATE outbox SET intentos = intentos + 1, ultimoError = :motivo WHERE seq = :seq")
    suspend fun registrarFallo(seq: Long, motivo: String)

    /** Suma un intento y pasa la fila a ERROR: el backend la rechazó y no se reenvía. */
    @Query("UPDATE outbox SET intentos = intentos + 1, ultimoError = :motivo, estado = 'ERROR' WHERE seq = :seq")
    suspend fun marcarError(seq: Long, motivo: String)

    /** Filas del alumno [alumnoId] por estado. Emite de nuevo ante cualquier cambio de la tabla. */
    @Query("SELECT estado, COUNT(*) AS cantidad FROM outbox WHERE alumnoId = :alumnoId GROUP BY estado")
    fun observarConteo(alumnoId: String): Flow<List<ConteoPorEstado>>
}

/** Resultado de [OutboxDao.observarConteo]. No es una tabla. */
data class ConteoPorEstado(
    val estado: String,
    val cantidad: Int,
)
