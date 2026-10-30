package com.glasser.android.feature.nutricion.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/*
 * Alimentos y porciones guardados en el celular (Room v8, D-104): los que trajeron la búsqueda en línea
 * y el escaneo. Cada fila es de un alumno ([alumnoId] en la clave): un alimento MANUAL es privado de
 * quien lo cargó (D-52), así que la copia de una cuenta nunca aparece en la búsqueda de otra. Las
 * porciones no cambian en el backend (D-73), así que una descarga nueva solo agrega o actualiza.
 */

/** Un alimento guardado. [nombreBusqueda] es nombre y marca normalizados para buscar sin mayúsculas ni acentos. */
@Entity(
    tableName = "alimento",
    primaryKeys = ["alumnoId", "id"],
    indices = [Index(value = ["alumnoId", "codigoBarras"])],
)
data class AlimentoEntity(
    val alumnoId: String,
    val id: String,
    val nombre: String,
    val marca: String?,
    val nombreBusqueda: String,
    val codigoBarras: String?,
    /** Tal como la manda el backend: `CURADURIA`, `OPEN_FOOD_FACTS` o `MANUAL`. */
    val fuente: String,
)

/** Una porción con sus macros: el único lugar donde se guardan macros de un alimento (regla 5). */
@Entity(
    tableName = "porcion_alimento",
    primaryKeys = ["alumnoId", "id"],
    foreignKeys = [
        ForeignKey(
            entity = AlimentoEntity::class,
            parentColumns = ["alumnoId", "id"],
            childColumns = ["alumnoId", "alimentoId"],
        ),
    ],
    indices = [Index(value = ["alumnoId", "alimentoId"])],
)
data class PorcionAlimentoEntity(
    val alumnoId: String,
    val id: String,
    val alimentoId: String,
    /** Posición en la respuesta del backend, que pone la base primero. */
    val orden: Int,
    val descripcion: String,
    val gramosCentesimas: Long,
    val kcalCentesimas: Long,
    val proteinasCentesimas: Long,
    val carbohidratosCentesimas: Long,
    val grasasCentesimas: Long,
    val base: Boolean,
)

/** Un alimento con sus porciones, ya filtradas por el mismo alumno. No es una tabla. */
data class AlimentoConPorciones(
    val alimento: AlimentoEntity,
    val porciones: List<PorcionAlimentoEntity>,
)
