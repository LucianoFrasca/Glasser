package com.glasser.android.feature.engagement.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/*
 * Engagement en Room (v11, D-165). Todo es caché de lo que calcula el backend: no hay registros del alumno ni
 * filas en la cola, así que el logout borra todas estas tablas (D-168). Cada tabla lleva el alumnoId o el
 * coachId en la clave. Los decimales van en centésimas (`Long`), las fechas como ISO (`AAAA-MM-DD`) y los
 * instantes en milisegundos. `actualizadoEnMillis` es cuándo se bajó la copia (engagement.md 0.4).
 */

/** La racha del alumno: una fila por alumno. [ultimaActividad] es `null` si nunca hubo actividad. */
@Entity(tableName = "racha_alumno")
data class RachaAlumnoEntity(
    @PrimaryKey val alumnoId: String,
    val rachaActual: Int,
    val rachaMaxima: Int,
    val ultimaActividad: String?,
    val enRiesgoHoy: Boolean,
    val diasActivosEstaSemana: Int,
    val actualizadaEnMillis: Long,
)

/**
 * Marca de que el tablero de [coachId] se bajó: sin ella el tablero nunca se bajó; con ella y sin filas en
 * [TableroAlumnoEntity], el coach no tiene alumnos para seguir.
 */
@Entity(tableName = "tablero_coach")
data class TableroCoachEntity(
    @PrimaryKey val coachId: String,
    val actualizadoEnMillis: Long,
)

/** Una fila del tablero. [orden] es la posición en la respuesta (por nombre); sin peso ni datos de salud. */
@Entity(tableName = "tablero_alumno", primaryKeys = ["coachId", "alumnoId"])
data class TableroAlumnoEntity(
    val coachId: String,
    val alumnoId: String,
    val orden: Int,
    val nombre: String,
    val entrenamientosSemana: Int,
    val adherenciaCentesimas: Long?,
    val rachaActual: Int,
    val ultimaActividad: String?,
    val inactivo: Boolean,
)

/** Una alerta abierta de una fila del tablero. [orden] es su posición en la respuesta (de la más nueva). */
@Entity(
    tableName = "tablero_alerta",
    primaryKeys = ["coachId", "id"],
    indices = [Index(value = ["alumnoId"])],
)
data class TableroAlertaEntity(
    val coachId: String,
    val id: String,
    val alumnoId: String,
    val orden: Int,
    val tipo: String,
    val estado: String,
    val semanaInicio: String,
    val creadaEnMillis: Long,
    val vistaEnMillis: Long?,
    val valor: Int?,
)

/** Marca de que las alertas de [alumnoId] se bajaron para [coachId] (aunque no tenga ninguna). */
@Entity(tableName = "alertas_descargadas", primaryKeys = ["coachId", "alumnoId"])
data class AlertasDescargadasEntity(
    val coachId: String,
    val alumnoId: String,
    val actualizadoEnMillis: Long,
)

/** Una de las últimas alertas de un alumno (abierta o vista), como las lista el coach. */
@Entity(
    tableName = "alerta_alumno",
    primaryKeys = ["coachId", "id"],
    indices = [Index(value = ["alumnoId"])],
)
data class AlertaAlumnoEntity(
    val coachId: String,
    val id: String,
    val alumnoId: String,
    val orden: Int,
    val tipo: String,
    val estado: String,
    val semanaInicio: String,
    val creadaEnMillis: Long,
    val vistaEnMillis: Long?,
    val valor: Int?,
)

/**
 * Resumen de una semana cerrada de [alumnoId], el propio (alumno) o uno de sus alumnos (coach). La variación de
 * peso es un dato de salud: solo vive acá, nunca en el tablero ni en las alertas.
 */
@Entity(tableName = "resumen_semanal", primaryKeys = ["alumnoId", "semanaInicio"])
data class ResumenSemanalEntity(
    val alumnoId: String,
    val semanaInicio: String,
    val semanaFin: String,
    val entrenamientos: Int,
    val series: Int,
    val volumenCentesimasKg: Long,
    val comidasRegistradas: Int,
    val comidasAsignadas: Int,
    val adherenciaCentesimas: Long?,
    val rachaAlCierre: Int,
    val variacionPesoCentesimasKg: Long?,
    val calculadoEnMillis: Long,
    val actualizadoEnMillis: Long,
)

/**
 * El tablero entero leído en una sola consulta (marca, filas y alertas), así nunca se ve una mezcla de una
 * descarga vieja y una nueva. No es una tabla. La relación de las alertas es por alumnoId: el mapper descarta
 * las de otro coach.
 */
data class TableroConAlumnosFila(
    @Embedded val marca: TableroCoachEntity,
    @Relation(entity = TableroAlumnoEntity::class, parentColumn = "coachId", entityColumn = "coachId")
    val alumnos: List<TableroAlumnoConAlertasFila>,
)

/** Una fila del tablero con sus alertas abiertas. No es una tabla. */
data class TableroAlumnoConAlertasFila(
    @Embedded val alumno: TableroAlumnoEntity,
    @Relation(parentColumn = "alumnoId", entityColumn = "alumnoId")
    val alertas: List<TableroAlertaEntity>,
)

/** Las alertas de un alumno con su marca de descarga, en una sola consulta. No es una tabla. */
data class AlertasDescargadasFila(
    @Embedded val marca: AlertasDescargadasEntity,
    @Relation(parentColumn = "alumnoId", entityColumn = "alumnoId")
    val alertas: List<AlertaAlumnoEntity>,
)
