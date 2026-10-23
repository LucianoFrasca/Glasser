package com.glasser.android.core.sync

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.util.UUID

/**
 * Cola de salida (outbox) genérica: una fila por operación que el alumno registró sin depender de la
 * red (CLAUDE.md, regla 2). Se inserta en la misma transacción que la escritura local y la envía el
 * [SyncWorker] (D-53).
 *
 * - [seq]: autoincremental, da el orden FIFO. Una fila hija siempre se encola después que su padre,
 *   así que nunca se envía antes.
 * - [id]: UUID v4 de la fila, generado en el dispositivo.
 * - [alumnoId]: dueño de la fila. El worker solo envía las del alumno de la sesión actual, porque usa
 *   su token; las de otra cuenta quedan intactas (D-53, D-55).
 * - [tipoOperacion]: elige el [ManejadorDeOperacion] que la envía.
 * - [entidad] y [entidadId]: qué registro local representa. [entidadId] es el UUID que el backend
 *   usa como clave de idempotencia cuando el endpoint lo recibe (D-10).
 * - [payload]: JSON con lo mínimo para armar el request, sin depender de otras tablas (el logout las
 *   borra, D-55). No lleva tokens ni datos que el request no necesite.
 * - [intentos] y [ultimoError]: intentos de envío fallidos y el último motivo, como código técnico
 *   (por ejemplo `HTTP 503`), nunca un texto del backend.
 * - [estado]: [EstadoOutbox.PENDIENTE] o [EstadoOutbox.ERROR]. Una fila enviada se borra.
 */
@Entity(
    tableName = "outbox",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["alumnoId", "estado"]),
    ],
)
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val id: String,
    val alumnoId: String,
    val tipoOperacion: String,
    val entidad: String,
    val entidadId: String,
    val payload: String,
    @ColumnInfo(name = "creadoEn") val creadoEnMillis: Long,
    val intentos: Int,
    val ultimoError: String?,
    val estado: String,
) {
    companion object {

        /** Fila nueva, pendiente y sin intentos, con un UUID v4 (`UUID.randomUUID()`, D-44). */
        fun nueva(
            alumnoId: String,
            tipoOperacion: String,
            entidad: String,
            entidadId: String,
            payload: String,
            creadoEn: Instant,
        ): OutboxEntity = OutboxEntity(
            id = UUID.randomUUID().toString(),
            alumnoId = alumnoId,
            tipoOperacion = tipoOperacion,
            entidad = entidad,
            entidadId = entidadId,
            payload = payload,
            creadoEnMillis = creadoEn.toEpochMilli(),
            intentos = 0,
            ultimoError = null,
            estado = EstadoOutbox.PENDIENTE,
        )
    }
}

/** Valores de [OutboxEntity.estado]. Se guardan como texto para que el esquema sea legible. */
object EstadoOutbox {
    /** Todavía no se envió, o falló de forma reintentable. */
    const val PENDIENTE = "PENDIENTE"

    /** El backend la rechazó (4xx no reintentable). No se reenvía ni se borra. */
    const val ERROR = "ERROR"
}
