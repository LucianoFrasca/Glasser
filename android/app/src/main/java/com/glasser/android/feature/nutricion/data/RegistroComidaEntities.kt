package com.glasser.android.feature.nutricion.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Registro local de comidas (Room v8, D-103). Lo escribe el repositorio en la misma transacción que su
 * fila de la cola (regla 2) y lo usa la UI para el día y el comparativo. Las claves foráneas no tienen
 * cascada (D-38, D-76): se borra de hijos a padres. Los macros no se guardan (regla 5): se calculan al
 * leer con la copia de la comida y las porciones guardadas.
 */

/**
 * Una comida registrada. [id] es el UUID v4 del dispositivo, la clave de idempotencia del backend (D-10).
 * [versionId] es la versión del plan con la que se registró (regla 4) y [copiaComida], la comida de esa
 * versión tal como estaba (nombre, orden y alimentos con lo asignado), porque la copia del plan se
 * reemplaza con cada versión nueva. [fecha] es la fecha local del celular en ISO (`AAAA-MM-DD`).
 * [descripcion] solo existe en una comida LIBRE. Una sola por alumno, comida y fecha, como el `UNIQUE` del
 * backend (D-101).
 */
@Entity(
    tableName = "registro_comida",
    indices = [
        Index(value = ["alumnoId", "comidaPlanificadaId", "fecha"], unique = true),
        Index(value = ["alumnoId", "fecha"]),
    ],
)
data class RegistroComidaEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val comidaPlanificadaId: String,
    val versionId: String,
    val fecha: String,
    val modalidad: String,
    val descripcion: String?,
    val copiaComida: CopiaComida,
    val creadoEnMillis: Long,
)

/**
 * Un alimento consumido de un EDITADO o un REEMPLAZADO, en la posición [orden] (desde 0) en que se
 * registró. Referencia al registro y no al alimento guardado: un alimento igual al planificado se
 * calcula con la copia de la comida y puede no estar en la tabla `alimento`.
 */
@Entity(
    tableName = "alimento_consumido",
    primaryKeys = ["registroId", "orden"],
    foreignKeys = [
        ForeignKey(entity = RegistroComidaEntity::class, parentColumns = ["id"], childColumns = ["registroId"]),
    ],
    indices = [Index(value = ["registroId"]), Index(value = ["alumnoId"])],
)
data class AlimentoConsumidoEntity(
    val registroId: String,
    val orden: Int,
    val alumnoId: String,
    val alimentoId: String,
    val porcionId: String,
    val cantidadCentesimas: Long,
)

/** Foto de la comida del plan al registrar (como `copiaDia` del entrenamiento, D-76). */
@Serializable
data class CopiaComida(
    val nombre: String,
    val orden: Int,
    val alimentos: List<CopiaAlimentoPlanificado>,
)

/** Un alimento planificado de la copia, con lo asignado que calculó el backend (D-102). */
@Serializable
data class CopiaAlimentoPlanificado(
    val id: String,
    val alimentoId: String,
    val nombre: String,
    val marca: String?,
    val porcionId: String,
    val porcionDescripcion: String,
    val porcionGramosCentesimas: Long,
    val cantidadCentesimas: Long,
    val kcalCentesimas: Long,
    val proteinasCentesimas: Long,
    val carbohidratosCentesimas: Long,
    val grasasCentesimas: Long,
    // Macros de la porción entera, si el plan los trajo (D-106). `null` por defecto: así se leen las
    // copias escritas antes de la v9, que no los tienen.
    val porcionKcalCentesimas: Long? = null,
    val porcionProteinasCentesimas: Long? = null,
    val porcionCarbohidratosCentesimas: Long? = null,
    val porcionGrasasCentesimas: Long? = null,
)

/** Convierte [CopiaComida] a texto JSON y de vuelta. Está registrado en `GlasserDatabase`. */
class CopiaComidaConverter {

    @TypeConverter
    fun aTexto(copia: CopiaComida): String = JSON.encodeToString(CopiaComida.serializer(), copia)

    @TypeConverter
    fun desdeTexto(texto: String): CopiaComida = JSON.decodeFromString(CopiaComida.serializer(), texto)

    private companion object {
        /** Ignora campos desconocidos para poder leer una copia escrita por una versión más nueva de la app. */
        val JSON = Json { ignoreUnknownKeys = true }
    }
}

/** Un registro con el estado de su fila en la cola (`null` si no tiene: ya se envió). No es una tabla. */
data class RegistroConEnvioFila(
    @Embedded val registro: RegistroComidaEntity,
    val estadoEnvio: String?,
)
