package com.glasser.android.feature.entrenamiento.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Sesión de entrenamiento del alumno, registrada en el dispositivo (D-76). La UI la lee de acá
 * (CLAUDE.md, regla 1) y la cola de salida la envía al backend.
 *
 * - [id]: UUID v4 generado en el dispositivo, clave de idempotencia del backend (D-44).
 * - [alumnoId]: dueño. Todas las consultas filtran por él, con el alumnoId de la sesión (regla 3).
 * - [diaRutinaId] y [versionRutina]: el día de la rutina que se entrena y su versión (regla 4).
 * - [diaOrden]: posición del día en la rutina, desde 0; con él se calcula el día sugerido.
 * - [diaNombre] y [copiaDia]: copia del día tal como estaba al empezar. La sesión no depende de la
 *   caché de la rutina, que se reemplaza en cada descarga y se borra en el logout.
 * - [estado]: [EstadoEntrenamiento.EN_CURSO] o [EstadoEntrenamiento.FINALIZADO]. Que haya una sola en
 *   curso por alumno lo garantiza el repositorio dentro de su transacción: Room no tiene índices
 *   parciales.
 * - [iniciadoEnMillis] y [finalizadoEnMillis] (`null` mientras está en curso), en epoch millis.
 */
@Entity(
    tableName = "entrenamiento",
    indices = [Index(value = ["alumnoId", "estado"])],
)
data class EntrenamientoEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val diaRutinaId: String,
    val versionRutina: Int,
    val diaOrden: Int,
    val diaNombre: String,
    val copiaDia: CopiaDia,
    val estado: String,
    @ColumnInfo(name = "iniciadoEn") val iniciadoEnMillis: Long,
    @ColumnInfo(name = "finalizadoEn") val finalizadoEnMillis: Long?,
)

/** Valores de [EntrenamientoEntity.estado], los mismos que usa el backend (D-44). */
object EstadoEntrenamiento {
    const val EN_CURSO = "EN_CURSO"
    const val FINALIZADO = "FINALIZADO"
}

/**
 * Copia de los ejercicios del día, en el orden de la rutina. Se guarda como JSON en una columna (D-76):
 * se escribe y se lee siempre entera junto con su sesión, nunca se consulta por partes.
 */
@Serializable
data class CopiaDia(
    val ejercicios: List<EjercicioCopiado>,
)

/**
 * Un ejercicio del día con sus parámetros. [id] es el del ejercicio de la rutina (lo que la serie
 * manda como `ejercicioRutinaId`) y [ejercicioId] el del catálogo. Ninguno tiene clave foránea: es una
 * copia y sobrevive a que la rutina o el catálogo locales cambien.
 */
@Serializable
data class EjercicioCopiado(
    val id: String,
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

/** Convierte [CopiaDia] a texto JSON y de vuelta. Está registrado en `GlasserDatabase`. */
class CopiaDiaConverter {

    @TypeConverter
    fun aTexto(copia: CopiaDia): String = JSON.encodeToString(CopiaDia.serializer(), copia)

    @TypeConverter
    fun desdeTexto(texto: String): CopiaDia = JSON.decodeFromString(CopiaDia.serializer(), texto)

    private companion object {
        /** Ignora campos desconocidos para poder leer una copia escrita por una versión más nueva de la app. */
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
