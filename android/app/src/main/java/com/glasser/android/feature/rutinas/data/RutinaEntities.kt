package com.glasser.android.feature.rutinas.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Copia local de la versión vigente de la rutina de un alumno, una fila por alumno (D-47). La lee la
 * UI (CLAUDE.md, regla 1); la red solo la reemplaza entera junto con sus días y ejercicios.
 * [coachId] es el coach de la sesión que la trajo, o `null` si la trajo el propio alumno (D-58): las
 * consultas filtran por él para que otra sesión en el mismo dispositivo no la vea.
 * [fechaInicioMillis] en epoch millis (D-27).
 */
@Entity(tableName = "rutina_vigente")
data class RutinaVigenteEntity(
    @PrimaryKey val alumnoId: String,
    val coachId: String?,
    val version: Int,
    val fechaInicioMillis: Long,
)

/** Día de la versión vigente. [orden] es la posición en la lista del backend, desde 0. */
@Entity(
    tableName = "dia_rutina_vigente",
    foreignKeys = [
        ForeignKey(
            entity = RutinaVigenteEntity::class,
            parentColumns = ["alumnoId"],
            childColumns = ["alumnoId"],
        ),
    ],
    indices = [Index("alumnoId")],
)
data class DiaRutinaVigenteEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val orden: Int,
    val nombre: String,
)

/**
 * Ejercicio planificado de un día de la versión vigente. [ejercicioId] es el id del catálogo **sin
 * clave foránea** a `ejercicio`: el catálogo local se reemplaza entero al sincronizar (D-46) y una
 * clave foránea haría fallar ese borrado. Por eso [nombre] y [grupoMuscular] se guardan como vienen
 * en la respuesta. [alumnoId] se repite para poder borrar todo lo de un alumno sin subconsultas.
 */
@Entity(
    tableName = "ejercicio_rutina_vigente",
    foreignKeys = [
        ForeignKey(
            entity = DiaRutinaVigenteEntity::class,
            parentColumns = ["id"],
            childColumns = ["diaId"],
        ),
    ],
    indices = [Index("diaId"), Index("alumnoId")],
)
data class EjercicioRutinaVigenteEntity(
    @PrimaryKey val id: String,
    val diaId: String,
    val alumnoId: String,
    val orden: Int,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
    val nota: String?,
)

/** Un día con sus ejercicios, leído en una sola consulta. No es una tabla. */
data class DiaConEjerciciosFila(
    @Embedded val dia: DiaRutinaVigenteEntity,
    @Relation(parentColumn = "id", entityColumn = "diaId")
    val ejercicios: List<EjercicioRutinaVigenteEntity>,
)

/** La rutina vigente con sus días y ejercicios. El orden se aplica en el mapper, con [DiaRutinaVigenteEntity.orden]. */
data class RutinaVigenteFila(
    @Embedded val rutina: RutinaVigenteEntity,
    @Relation(entity = DiaRutinaVigenteEntity::class, parentColumn = "alumnoId", entityColumn = "alumnoId")
    val dias: List<DiaConEjerciciosFila>,
)
