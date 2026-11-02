package com.glasser.android.feature.nutricion.data

import java.math.BigDecimal
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

/*
 * DTOs de red de la nutrición, con los nombres de los records del backend (`domain/nutricion/dto`). Los
 * decimales (`BigDecimal` en el backend: cantidades, gramos, kcal y macros) se leen y escriben como
 * centésimas en `Long` con [CentesimasSerializer], nunca a través de `Double`. Ningún campo de un request
 * tiene valor por defecto: así sus `null` se mandan explícitos. Solo un campo de respuesta agregado después
 * ([AlimentoPlanificadoDto.macrosPorcion]) lo tiene, para leer un backend que todavía no lo manda.
 */

/** `MacrosResponse`: kcal y macros con 2 decimales. */
@Serializable
data class MacrosDto(
    @Serializable(with = CentesimasSerializer::class) val kcal: Long,
    @Serializable(with = CentesimasSerializer::class) val proteinas: Long,
    @Serializable(with = CentesimasSerializer::class) val carbohidratos: Long,
    @Serializable(with = CentesimasSerializer::class) val grasas: Long,
)

/** `PlanAlimentacionResponse`. [fechaInicio] es un `Instant` ISO-8601; los días vienen en orden de semana. */
@Serializable
data class PlanAlimentacionDto(
    val versionId: String,
    val version: Int,
    val fechaInicio: String,
    val dias: List<DiaPlanDto>,
)

/** `DiaPlanResponse`. [diaSemana] es `LUNES` a `DOMINGO`. */
@Serializable
data class DiaPlanDto(
    val id: String,
    val diaSemana: String,
    val totales: MacrosDto,
    val comidas: List<ComidaPlanificadaDto>,
)

/** `ComidaPlanificadaResponse`. El orden es el de la lista. */
@Serializable
data class ComidaPlanificadaDto(
    val id: String,
    val nombre: String,
    val alimentos: List<AlimentoPlanificadoDto>,
)

/**
 * `AlimentoPlanificadoResponse`. [macros] es `cantidad × macros de la porción`, ya calculado por el backend;
 * [macrosPorcion], los de una porción entera (D-106), `null` si el backend es anterior a ese campo.
 */
@Serializable
data class AlimentoPlanificadoDto(
    val id: String,
    val alimentoId: String,
    val nombre: String,
    val marca: String?,
    val porcionId: String,
    val porcionDescripcion: String,
    @Serializable(with = CentesimasSerializer::class) val porcionGramos: Long,
    @Serializable(with = CentesimasSerializer::class) val cantidad: Long,
    val macros: MacrosDto,
    val macrosPorcion: MacrosDto? = null,
)

/** `AlimentoResponse`. [fuente] es `CURADURIA`, `OPEN_FOOD_FACTS` o `MANUAL`; la porción base va primero. */
@Serializable
data class AlimentoDto(
    val id: String,
    val nombre: String,
    val marca: String?,
    val codigoBarras: String?,
    val fuente: String,
    val porciones: List<PorcionDto>,
)

/** `PorcionResponse`: los macros de la porción entera. */
@Serializable
data class PorcionDto(
    val id: String,
    val descripcion: String,
    @Serializable(with = CentesimasSerializer::class) val gramos: Long,
    @Serializable(with = CentesimasSerializer::class) val kcal: Long,
    @Serializable(with = CentesimasSerializer::class) val proteinas: Long,
    @Serializable(with = CentesimasSerializer::class) val carbohidratos: Long,
    @Serializable(with = CentesimasSerializer::class) val grasas: Long,
    val base: Boolean,
)

/** `AlimentosPaginaResponse`: 50 por página, fijo. */
@Serializable
data class AlimentosPaginaDto(
    val contenido: List<AlimentoDto>,
    val pagina: Int,
    val tamanio: Int,
    val totalElementos: Long,
    val totalPaginas: Int,
)

/**
 * `POST /api/alimentos` (`CrearAlimentoRequest`): un alimento MANUAL con una porción. [marca] y
 * [codigoBarras] van `null` explícitos cuando no hay.
 */
@Serializable
data class CrearAlimentoRequestDto(
    val nombre: String,
    val marca: String?,
    val codigoBarras: String?,
    val porcion: PorcionRequestDto,
)

/** `PorcionRequest`: los macros de la porción entera, con 2 decimales. */
@Serializable
data class PorcionRequestDto(
    val descripcion: String,
    @Serializable(with = CentesimasSerializer::class) val gramos: Long,
    @Serializable(with = CentesimasSerializer::class) val kcal: Long,
    @Serializable(with = CentesimasSerializer::class) val proteinas: Long,
    @Serializable(with = CentesimasSerializer::class) val carbohidratos: Long,
    @Serializable(with = CentesimasSerializer::class) val grasas: Long,
)

/**
 * `POST /api/alumno/registros-comida` (`RegistrarComidaRequest`). Es también el payload de la fila
 * `COMIDA_REGISTRADA` de la cola (D-103). [fecha] es `AAAA-MM-DD`; [alimentos] es `null` salvo en EDITADO
 * y REEMPLAZADO y [descripcion] es `null` salvo en LIBRE. Los macros no se mandan: los calcula el servidor.
 */
@Serializable
data class RegistrarComidaRequestDto(
    val id: String,
    val comidaPlanificadaId: String,
    val fecha: String,
    val modalidad: String,
    val alimentos: List<AlimentoConsumidoRequestDto>?,
    val descripcion: String?,
)

/** `AlimentoConsumidoRequest`. [cantidad] viaja como número decimal con 2 decimales. */
@Serializable
data class AlimentoConsumidoRequestDto(
    val alimentoId: String,
    val porcionId: String,
    @Serializable(with = CentesimasSerializer::class) val cantidad: Long,
)

/**
 * `PUT /api/alumnos/{alumnoId}/plan-alimentacion` (`GuardarPlanAlimentacionRequest`): el plan completo del coach.
 * La respuesta es un [PlanAlimentacionDto], el mismo `PlanAlimentacionResponse` que lee el alumno.
 */
@Serializable
data class GuardarPlanAlimentacionRequestDto(
    val dias: List<DiaPlanRequestDto>,
)

/** `DiaPlanRequest`. [diaSemana] es `LUNES` a `DOMINGO`; [comidas] puede ir vacía (día de descanso). */
@Serializable
data class DiaPlanRequestDto(
    val diaSemana: String,
    val comidas: List<ComidaPlanificadaRequestDto>,
)

/** `ComidaPlanificadaRequest`. El orden de [alimentos] es el que ve el alumno. */
@Serializable
data class ComidaPlanificadaRequestDto(
    val nombre: String,
    val alimentos: List<AlimentoPlanificadoRequestDto>,
)

/** `AlimentoPlanificadoRequest`. [cantidad] viaja como número decimal con 2 decimales; los macros los calcula el servidor. */
@Serializable
data class AlimentoPlanificadoRequestDto(
    val alimentoId: String,
    val porcionId: String,
    @Serializable(with = CentesimasSerializer::class) val cantidad: Long,
)

/**
 * Lee y escribe un decimal JSON como centésimas en `Long` (`60.50` ↔ `6050`, `250` ↔ `25000`), sin pasar
 * por `Double`. Escribe un literal exacto con 2 decimales (`BigDecimal.valueOf(centésimas, 2)`), como
 * `CentesimasComoKgSerializer` del entrenamiento (D-78). Rechaza un texto entre comillas o un número con
 * más de 2 decimales significativos.
 */
object CentesimasSerializer : KSerializer<Long> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.glasser.android.Centesimas", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Long) {
        val json = encoder as? JsonEncoder ?: throw SerializationException("Un decimal solo se escribe como JSON")
        json.encodeJsonElement(JsonUnquotedLiteral(BigDecimal.valueOf(value, 2).toPlainString()))
    }

    override fun deserialize(decoder: Decoder): Long {
        val json = decoder as? JsonDecoder ?: throw SerializationException("Un decimal solo se lee como JSON")
        val elemento = json.decodeJsonElement()
        if (elemento !is JsonPrimitive || elemento.isString) throw SerializationException("El valor no es un número")
        return try {
            BigDecimal(elemento.content).movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            throw SerializationException("El valor tiene más de 2 decimales o no entra en un Long")
        } catch (_: NumberFormatException) {
            throw SerializationException("El valor no es un número")
        }
    }
}
