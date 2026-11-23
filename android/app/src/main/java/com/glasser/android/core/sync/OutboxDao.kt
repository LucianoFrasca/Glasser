package com.glasser.android.core.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {

    @Insert
    suspend fun insertar(fila: OutboxEntity)

    /**
     * La fila pendiente más vieja (FIFO por `seq`) del alumno [alumnoId], o `null` si no hay. No se
     * filtra por `elegibleDesde`: si se salteara una fila retenida se enviarían las siguientes antes que
     * ella. Quien procesa la cola decide con [estaRetenida] si espera (D-77).
     */
    @Query("SELECT * FROM outbox WHERE alumnoId = :alumnoId AND estado = 'PENDIENTE' ORDER BY seq LIMIT 1")
    suspend fun primeraPendiente(alumnoId: String): OutboxEntity?

    @Query("DELETE FROM outbox WHERE seq = :seq")
    suspend fun borrar(seq: Long)

    /**
     * Suma un intento fallido (un 5xx, que cuenta para el tope de D-75) y guarda el motivo; la fila
     * sigue en su estado actual.
     */
    @Query("UPDATE outbox SET intentos = intentos + 1, ultimoError = :motivo WHERE seq = :seq")
    suspend fun registrarFallo(seq: Long, motivo: String)

    /**
     * Guarda el motivo de una espera que no es culpa de la fila (sin conexión, 408, 429, 401, 409 de
     * concurrencia) sin sumar intentos: no cuenta para el tope (D-75).
     */
    @Query("UPDATE outbox SET ultimoError = :motivo WHERE seq = :seq")
    suspend fun registrarEspera(seq: Long, motivo: String)

    /** Suma un intento y pasa la fila a ERROR: el backend la rechazó y no se reenvía. */
    @Query("UPDATE outbox SET intentos = intentos + 1, ultimoError = :motivo, estado = 'ERROR' WHERE seq = :seq")
    suspend fun marcarError(seq: Long, motivo: String)

    /**
     * Filas del alumno [alumnoId] por tipo de operación y estado, para contar series aparte de las
     * operaciones de la sesión y del consentimiento. Emite de nuevo ante cualquier cambio de la tabla.
     */
    @Query(
        "SELECT tipoOperacion, estado, COUNT(*) AS cantidad FROM outbox WHERE alumnoId = :alumnoId " +
            "GROUP BY tipoOperacion, estado",
    )
    fun observarConteoPorTipo(alumnoId: String): Flow<List<ConteoPorTipoYEstado>>

    /**
     * Deshacer (D-77): borra las filas pendientes del registro [entidadId] del alumno [alumnoId] solo si
     * siguen retenidas y dentro de la ventana de deshacer: faltan más de [margenMillis] para que sean
     * elegibles y no más de [retencionMaximaMillis] (con más, el reloj retrocedió y la fila ya cuenta
     * como elegible). La condición y el borrado son una sola sentencia, así no hay una ventana entre
     * preguntar si se puede deshacer y borrar en la que la cola tome la fila. Devuelve cuántas borró: 0
     * significa que ya no se puede deshacer.
     */
    @Query(
        "DELETE FROM outbox WHERE alumnoId = :alumnoId AND entidadId = :entidadId AND estado = 'PENDIENTE' " +
            "AND elegibleDesde IS NOT NULL AND :ahoraMillis < elegibleDesde - :margenMillis " +
            "AND elegibleDesde - :ahoraMillis <= :retencionMaximaMillis",
    )
    suspend fun borrarRetenida(
        alumnoId: String,
        entidadId: String,
        ahoraMillis: Long,
        margenMillis: Long,
        retencionMaximaMillis: Long,
    ): Int

    /**
     * El procesador toma la fila [seq] para enviarla: deja de estar retenida (`elegibleDesde` pasa a
     * NULL), así [borrarRetenida] ya no puede borrarla, sin importar lo que haga el reloj mientras se
     * envía (D-80). Devuelve 0 si la fila ya no existe, es decir, si se deshizo justo antes: entonces no
     * hay que enviarla.
     */
    @Query("UPDATE outbox SET elegibleDesde = NULL WHERE seq = :seq")
    suspend fun liberarRetencion(seq: Long): Int

    /**
     * Borra las filas de tipo [tipoOperacion] del registro [entidadId] del alumno [alumnoId], en cualquier
     * estado (D-129, D-132). Devuelve cuántas borró.
     */
    @Query("DELETE FROM outbox WHERE alumnoId = :alumnoId AND tipoOperacion = :tipoOperacion AND entidadId = :entidadId")
    suspend fun borrarDeEntidad(alumnoId: String, tipoOperacion: String, entidadId: String): Int

    /**
     * Eliminar la cuenta (RNF-29): borra todas las filas del alumno [alumnoId], en cualquier estado. La cuenta ya
     * no existe en el backend, así que no hay a quién enviarlas. Las de otras cuentas no se tocan (D-57).
     */
    @Query("DELETE FROM outbox WHERE alumnoId = :alumnoId")
    suspend fun borrarDelAlumno(alumnoId: String)
}

/** Resultado de [OutboxDao.observarConteoPorTipo]. No es una tabla. */
data class ConteoPorTipoYEstado(
    val tipoOperacion: String,
    val estado: String,
    val cantidad: Int,
)
