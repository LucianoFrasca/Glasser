package com.glasser.android.feature.alumnos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Cola de salida del consentimiento del alumno. Aceptar el consentimiento es una acción del alumno
 * que tiene que funcionar sin conexión (CLAUDE.md, regla 2): se escribe acá y en el alumno dentro de
 * la misma transacción, y WorkManager la sincroniza más tarde (parte 10).
 *
 * [id] es un UUID generado en el dispositivo, que el backend usa como clave de idempotencia: un
 * reenvío no vuelve a aceptar nada. Solo hay alta y borrado; la fila se borra cuando se sincronizó.
 */
@Entity(tableName = "consentimiento_outbox")
data class ConsentimientoOutboxEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    @ColumnInfo(name = "creadoEn") val creadoEnMillis: Long,
)
