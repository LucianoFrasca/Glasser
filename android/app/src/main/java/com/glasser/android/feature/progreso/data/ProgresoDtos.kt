package com.glasser.android.feature.progreso.data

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
 * DTOs de red del progreso, con los nombres de los records del backend (`domain/progreso/dto`). Los kg
 * (`BigDecimal` con 1 decimal en el backend) se leen y escriben como décimas en `Int` con
 * [DecimasKgSerializer], nunca a través de `Double`. Las fechas viajan como `AAAA-MM-DD` y los ids como UUID.
 */

/** `RegistroPesoRequest`: la fecha va en la ruta. */
@Serializable
data class RegistrarPesoRequestDto(
    val id: String,
    @Serializable(with = DecimasKgSerializer::class) val kg: Int,
)

/** `RegistroPesoResponse`. */
@Serializable
data class RegistroPesoResponseDto(
    val id: String,
    val fecha: String,
    @Serializable(with = DecimasKgSerializer::class) val kg: Int,
)

/** `FotoProgresoResponse`: solo metadatos, sin rutas (D-116). [creadoEn] es un `Instant` ISO-8601. */
@Serializable
data class FotoProgresoResponseDto(
    val id: String,
    val fecha: String,
    val creadoEn: String,
)

/** Payload de `PESO_REGISTRADO` (D-129): la fecha de la ruta y el cuerpo exacto del request. */
@Serializable
data class PesoRegistradoPayload(
    val fecha: String,
    val cuerpo: RegistrarPesoRequestDto,
)

/**
 * Payload de `FOTO_SUBIDA` (D-130): solo el id y la fecha. El archivo no va en la cola: el manejador lo lee
 * de [AlmacenDeFotos] en el momento de subirlo.
 */
@Serializable
data class FotoSubidaPayload(
    val id: String,
    val fecha: String,
)

/**
 * Lee y escribe un decimal JSON como décimas en `Int` (`72.5` ↔ `725`, `80` ↔ `800`), sin pasar por
 * `Double`, como `CentesimasSerializer` de la nutrición. Escribe un literal exacto con 1 decimal
 * (`BigDecimal.valueOf(décimas, 1)`) y rechaza un texto entre comillas o un número con más de 1 decimal
 * significativo.
 */
object DecimasKgSerializer : KSerializer<Int> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.glasser.android.DecimasKg", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Int) {
        val json = encoder as? JsonEncoder ?: throw SerializationException("Un decimal solo se escribe como JSON")
        json.encodeJsonElement(JsonUnquotedLiteral(BigDecimal.valueOf(value.toLong(), 1).toPlainString()))
    }

    override fun deserialize(decoder: Decoder): Int {
        val json = decoder as? JsonDecoder ?: throw SerializationException("Un decimal solo se lee como JSON")
        val elemento = json.decodeJsonElement()
        if (elemento !is JsonPrimitive || elemento.isString) throw SerializationException("El valor no es un número")
        return try {
            BigDecimal(elemento.content).movePointRight(1).intValueExact()
        } catch (_: ArithmeticException) {
            throw SerializationException("El valor tiene más de 1 decimal o no entra en un Int")
        } catch (_: NumberFormatException) {
            throw SerializationException("El valor no es un número")
        }
    }
}
