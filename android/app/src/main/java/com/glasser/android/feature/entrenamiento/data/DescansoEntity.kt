package com.glasser.android.feature.entrenamiento.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Descanso en curso entre series (D-83). Una fila como máximo por sesión en curso, y como hay una sola
 * sesión en curso por alumno, una como máximo por alumno.
 *
 * - [entrenamientoId]: clave primaria y clave foránea sin cascada a `entrenamiento` (como D-76). El
 *   descanso se borra antes que su sesión: al finalizarla ya no existe.
 * - [alumnoId]: dueño, para filtrar con el alumnoId de la sesión (regla 3).
 * - [serieId]: la serie que lo abrió. Sin clave foránea: deshacer esa serie borra el descanso en la
 *   misma transacción.
 * - [finEnMillis]: instante absoluto de fin, en epoch millis. No es un contador: la cuenta atrás sale
 *   de la hora.
 * - [totalSegundos]: duración completa, contando cada "+30 s" (base de la barra de progreso).
 * - [avisado]: ya se avisó el fin (notificación o reapertura después del fin); no se repite.
 */
@Entity(
    tableName = "descanso",
    foreignKeys = [
        ForeignKey(
            entity = EntrenamientoEntity::class,
            parentColumns = ["id"],
            childColumns = ["entrenamientoId"],
        ),
    ],
)
data class DescansoEntity(
    @PrimaryKey val entrenamientoId: String,
    val alumnoId: String,
    val serieId: String,
    @ColumnInfo(name = "finEn") val finEnMillis: Long,
    val totalSegundos: Int,
    val avisado: Boolean,
)
