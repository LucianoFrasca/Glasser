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
 * [SyncWorker] (D-55).
 *
 * - [seq]: autoincremental, da el orden FIFO. Una fila hija siempre se encola después que su padre,
 *   así que nunca se envía antes.
 * - [id]: UUID v4 de la fila, generado en el dispositivo.
 * - [alumnoId]: dueño de la fila. El worker solo envía las del alumno de la sesión actual, porque usa
 *   su token; las de otra cuenta quedan intactas (D-55, D-57).
 * - [tipoOperacion]: elige el [ManejadorDeOperacion] que la envía.
 * - [entidad] y [entidadId]: qué registro local representa. [entidadId] es el UUID que el backend
 *   usa como clave de idempotencia cuando el endpoint lo recibe (D-10).
 * - [payload]: JSON con lo mínimo para armar el request, sin depender de otras tablas (el logout las
 *   borra, D-57). No lleva tokens ni datos que el request no necesite. Se guarda cifrado: se escribe
 *   solo con [ColaDeSalida] y se lee con [CifradorDeCola] (D-74).
 * - [intentos]: fallos que cuentan para el tope de reintentos (5xx) más el que la pasa a ERROR. Las
 *   esperas que no son culpa de la fila (sin conexión, 408, 429, 401, 409 de concurrencia) no suman
 *   (D-75).
 * - [ultimoError]: el último motivo, como código técnico (por ejemplo `HTTP 503`), nunca un texto del
 *   backend ni el payload (regla 9).
 * - [estado]: [EstadoOutbox.PENDIENTE] o [EstadoOutbox.ERROR]. Una fila enviada se borra.
 * - [elegibleDesdeMillis]: desde cuándo se puede enviar, en epoch millis, o `null` si ya se puede. Una
 *   serie recién registrada queda retenida unos segundos para poder deshacerla (D-77); las reglas
 *   están en `Retencion.kt`. La consulta de la cola no la filtra por hora, para no romper el FIFO.
 *
 * El índice por [entidadId] lo usan el estado de envío de cada serie y la limpieza del logout.
 */
@Entity(
    tableName = "outbox",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["alumnoId", "estado"]),
        Index(value = ["entidadId"]),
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
    @ColumnInfo(name = "elegibleDesde") val elegibleDesdeMillis: Long?,
) {
    companion object {

        /**
         * Fila nueva, pendiente y sin intentos, con un UUID v4 (`UUID.randomUUID()`, D-44). Sin
         * [elegibleDesde] se puede enviar ya.
         */
        fun nueva(
            alumnoId: String,
            tipoOperacion: String,
            entidad: String,
            entidadId: String,
            payload: String,
            creadoEn: Instant,
            elegibleDesde: Instant? = null,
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
            elegibleDesdeMillis = elegibleDesde?.toEpochMilli(),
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
