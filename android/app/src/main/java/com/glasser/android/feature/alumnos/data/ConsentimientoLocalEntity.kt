package com.glasser.android.feature.alumnos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Marca local de que el alumno [alumnoId] aceptó el consentimiento en este dispositivo (D-61). La
 * escribe `aceptarConsentimiento` en la misma transacción que la fila de la cola de salida, y la lee
 * la pantalla de consentimiento para no volver a mostrarse, con o sin red.
 *
 * Es un dato mínimo, sin nada de salud: el id y la fecha (epoch millis, UTC). No es parte de los
 * datos de usuario que borran el logout y el login (`DatosLocalesDeUsuario`): como la cola, sobrevive
 * al cierre de sesión, para que el mismo alumno no vuelva a ver el consentimiento al entrar de nuevo.
 */
@Entity(tableName = "consentimiento_local")
data class ConsentimientoLocalEntity(
    @PrimaryKey val alumnoId: String,
    @ColumnInfo(name = "aceptadoEn") val aceptadoEnMillis: Long,
)
