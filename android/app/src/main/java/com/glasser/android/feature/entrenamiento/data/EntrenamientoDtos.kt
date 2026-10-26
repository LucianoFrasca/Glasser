package com.glasser.android.feature.entrenamiento.data

import java.math.BigDecimal
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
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
 * Cuerpos de los requests de `EntrenamientoAlumnoController` (parte 9, D-44). Las fechas viajan como
 * texto ISO-8601 (`Instant.toString()`). Ningún campo tiene valor por defecto: así los `null` se
 * mandan explícitos (`"rir":null`, `"ejercicioRutinaId":null`), como los documenta el contrato.
 * Los mismos objetos son el payload de la cola de salida (D-78).
 */

/** `POST /api/alumno/entrenamientos` (`IniciarEntrenamientoRequest`). La versión la deriva el servidor del día. */
@Serializable
data class IniciarEntrenamientoRequestDto(
    val id: String,
    val diaRutinaId: String,
    val iniciadoEn: String,
)

/**
 * `POST /api/alumno/entrenamientos/{entrenamientoId}/series` (`RegistrarSerieRequest`). El peso se
 * guarda en centésimas de kg y viaja como el número decimal `pesoKg` ([CentesimasComoKgSerializer]).
 */
@Serializable
data class RegistrarSerieRequestDto(
    val id: String,
    val ejercicioId: String,
    val ejercicioRutinaId: String?,
    val orden: Int,
    @SerialName("pesoKg")
    @Serializable(with = CentesimasComoKgSerializer::class)
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    val realizadaEn: String,
)

/** `POST /api/alumno/entrenamientos/{entrenamientoId}/finalizar` (`FinalizarEntrenamientoRequest`). */
@Serializable
data class FinalizarEntrenamientoRequestDto(
    val finalizadoEn: String,
)

/**
 * Payload de la fila `SERIE_REGISTRADA`: el cuerpo del request más el id de la sesión, que va en la
 * ruta. La cola no puede leerlo de otra tabla (D-55): el logout puede haberla limpiado.
 */
@Serializable
data class SerieRegistradaPayload(
    val entrenamientoId: String,
    val serie: RegistrarSerieRequestDto,
)

/**
 * Escribe centésimas de kg como un número JSON decimal exacto, con 2 decimales y sin pasar por
 * `Double` (`6050` → `60.50`, `5` → `0.05`): el backend lo lee como `BigDecimal` y exige hasta 3
 * enteros y 2 decimales. Lee el mismo formato de vuelta (el payload guardado en la cola) y rechaza
 * un texto entre comillas o un número con más de 2 decimales.
 */
object CentesimasComoKgSerializer : KSerializer<Int> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.glasser.android.CentesimasComoKg", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Int) {
        val json = encoder as? JsonEncoder ?: throw SerializationException("El peso solo se escribe como JSON")
        // `valueOf(centésimas, 2)` es `centésimas / 100` exacto, con escala 2.
        json.encodeJsonElement(JsonUnquotedLiteral(BigDecimal.valueOf(value.toLong(), 2).toPlainString()))
    }

    override fun deserialize(decoder: Decoder): Int {
        val json = decoder as? JsonDecoder ?: throw SerializationException("El peso solo se lee como JSON")
        val elemento = json.decodeJsonElement()
        if (elemento !is JsonPrimitive || elemento.isString) throw SerializationException("El peso no es un número")
        return try {
            BigDecimal(elemento.content).movePointRight(2).intValueExact()
        } catch (_: ArithmeticException) {
            throw SerializationException("El peso tiene más de 2 decimales o no entra en un Int")
        } catch (_: NumberFormatException) {
            throw SerializationException("El peso no es un número")
        }
    }
}
