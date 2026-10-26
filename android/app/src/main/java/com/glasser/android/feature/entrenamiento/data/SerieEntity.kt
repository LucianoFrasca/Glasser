package com.glasser.android.feature.entrenamiento.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Serie que el alumno registró en una sesión (D-76).
 *
 * - [id]: UUID v4 generado en el dispositivo, clave de idempotencia del backend (D-44).
 * - [entrenamientoId]: clave foránea sin cascada a `entrenamiento` (hijos antes que padres).
 * - [alumnoId]: dueño, repetido para filtrar sin join (regla 3).
 * - [ejercicioId]: el del catálogo, con lo que realmente se hizo. [ejercicioRutinaId] es el ejercicio
 *   de la rutina, o `null` para un ejercicio fuera del plan.
 * - [orden]: posición en la sesión, única dentro de ella.
 * - [pesoCentesimasKg]: peso en centésimas de kg (0 a 99.999, o sea 0 a 999,99 kg), entero para no
 *   arrastrar errores de punto flotante.
 * - [rir]: repeticiones en reserva, opcional: `null` es "no lo anotó", no 0.
 * - [realizadaEnMillis]: cuándo se registró, en epoch millis.
 */
@Entity(
    tableName = "serie",
    foreignKeys = [
        ForeignKey(
            entity = EntrenamientoEntity::class,
            parentColumns = ["id"],
            childColumns = ["entrenamientoId"],
        ),
    ],
    indices = [
        Index(value = ["entrenamientoId", "orden"], unique = true),
        Index(value = ["alumnoId"]),
    ],
)
data class SerieEntity(
    @PrimaryKey val id: String,
    val entrenamientoId: String,
    val alumnoId: String,
    val ejercicioId: String,
    val ejercicioRutinaId: String?,
    val orden: Int,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    @ColumnInfo(name = "realizadaEn") val realizadaEnMillis: Long,
)

/**
 * Una serie con su estado de envío, resuelto con la cola de salida por `entidadId`: `null` si no hay
 * fila (ya se envió), [com.glasser.android.core.sync.EstadoOutbox.PENDIENTE] si falta enviarla
 * (también mientras está retenida para deshacer) y [com.glasser.android.core.sync.EstadoOutbox.ERROR]
 * si el backend la rechazó. No es una tabla.
 */
data class SerieConEnvioFila(
    @Embedded val serie: SerieEntity,
    val estadoEnvio: String?,
)

/**
 * Una serie de la última sesión finalizada en la que el alumno hizo ese ejercicio, para "La última
 * vez". [sesionIniciadaEnMillis] es la fecha de esa sesión. No es una tabla.
 */
data class SerieAnteriorFila(
    val entrenamientoId: String,
    val ejercicioId: String,
    val orden: Int,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    val sesionIniciadaEnMillis: Long,
)
