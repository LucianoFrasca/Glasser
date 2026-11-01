package com.glasser.android.feature.progreso.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Progreso del alumno en Room (v10, D-128). Ninguna tabla guarda el estado de envío: sale de la fila de la
 * cola con el mismo `entidadId` (sin fila es enviado, `PENDIENTE` es sin enviar y `ERROR` es rechazado), como
 * las series y las comidas (D-76, D-105). Así el estado nunca se desincroniza de la cola, que es quien decide
 * si una fila pasa a ERROR.
 */

/**
 * El peso de un día. [id] es el UUID v4 del dispositivo, o el que trajo el backend. [fecha] es ISO
 * (`AAAA-MM-DD`) y [decimasKg], los kg en décimas (725 = 72,5 kg). Uno solo por alumno y fecha, como el
 * `UNIQUE` del backend (D-114): reemplazarlo es borrar la fila y escribir otra con un id nuevo.
 */
@Entity(
    tableName = "registro_peso",
    indices = [Index(value = ["alumnoId", "fecha"], unique = true)],
)
data class RegistroPesoEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val fecha: String,
    val decimasKg: Int,
)

/**
 * Una foto de progreso. [id] es el UUID v4 del dispositivo (o el del backend) y también el nombre de su
 * archivo en `filesDir/progreso/` ([AlmacenDeFotos]). [bytesLocal] es el tamaño del archivo en el celular, o
 * `null` si la foto está solo en el backend; no se guarda la ruta, que se deriva del id (D-128).
 */
@Entity(
    tableName = "foto_progreso",
    indices = [Index(value = ["alumnoId", "fecha"])],
)
data class FotoProgresoEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val fecha: String,
    val creadoEnMillis: Long,
    val bytesLocal: Long?,
)

/** Un peso con el estado de su fila en la cola (`null` si no tiene: ya se envió). No es una tabla. */
data class RegistroPesoConEnvioFila(
    @Embedded val peso: RegistroPesoEntity,
    val estadoEnvio: String?,
)

/** Una foto con el estado de su fila en la cola (`null` si no tiene: ya se subió). No es una tabla. */
data class FotoProgresoConEnvioFila(
    @Embedded val foto: FotoProgresoEntity,
    val estadoEnvio: String?,
)
