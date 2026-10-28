package com.glasser.android.feature.entrenamiento.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un ejercicio que el alumno cambió o sumó en una sesión (D-37, D-96). Los planificados sin cambios no tienen
 * fila: salen de la copia del día. Vive solo en el celular: no se envía (el backend se entera por cada serie,
 * que lleva el ejercicio que se hizo y el planificado que ocupa).
 *
 * - [id]: UUID v4 del dispositivo. En un extra es el id del ejercicio en la sesión.
 * - [entrenamientoId]: clave foránea sin cascada a `entrenamiento` (hijos antes que padres, como D-76).
 * - [alumnoId]: dueño, para filtrar con el alumnoId de la sesión (regla 3).
 * - [ejercicioId], [nombre] y [grupoMuscular]: el ejercicio del catálogo, con nombre y grupo copiados. Sin
 *   clave foránea a `ejercicio`, que se reemplaza entero en cada descarga del catálogo.
 * - [ejercicioRutinaId]: el planificado que reemplaza, o `null` en un extra. El índice único
 *   `(entrenamientoId, ejercicioRutinaId)` deja un solo reemplazo por planificado; SQLite no compara los `NULL`,
 *   así que admite varios extras.
 * - [orden]: en un extra, su posición después de los ejercicios del día; en un reemplazo, la del planificado.
 * - [seriesObjetivo]: las del planificado en un reemplazo; `null` en un extra, que no tiene objetivo.
 * - [descansoSegundos]: el del planificado en un reemplazo y el de un extra por defecto en un extra.
 */
@Entity(
    tableName = "ejercicio_de_sesion",
    foreignKeys = [
        ForeignKey(
            entity = EntrenamientoEntity::class,
            parentColumns = ["id"],
            childColumns = ["entrenamientoId"],
        ),
    ],
    indices = [Index(value = ["entrenamientoId", "ejercicioRutinaId"], unique = true)],
)
data class EjercicioDeSesionEntity(
    @PrimaryKey val id: String,
    val entrenamientoId: String,
    val alumnoId: String,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val ejercicioRutinaId: String?,
    val orden: Int,
    val seriesObjetivo: Int?,
    val descansoSegundos: Int,
)
