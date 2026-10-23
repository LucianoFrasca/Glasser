package com.glasser.android.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * `ApiError` del backend (`com.glasser.shared.error`): el formato único de error de la API.
 * [mensaje] está escrito en español para el usuario y [detalles] trae los errores por campo de un
 * `400` `VALIDACION` (vacío cuando no aplica).
 */
@Serializable
data class ApiErrorDto(
    val codigo: String,
    val mensaje: String,
    val detalles: List<DetalleCampoDto> = emptyList(),
)

/** `ApiError.DetalleCampo`. [campo] es la ruta del campo en el request, p. ej. `dias[0].nombre`. */
@Serializable
data class DetalleCampoDto(
    val campo: String,
    val mensaje: String,
)

/**
 * El cuerpo `ApiError` de una respuesta no exitosa, o `null` si no hay cuerpo o no tiene ese
 * formato. Consume el cuerpo: se llama una sola vez por excepción.
 */
fun HttpException.apiError(json: Json): ApiErrorDto? = try {
    response()?.errorBody()?.use { cuerpo -> json.decodeFromString<ApiErrorDto>(cuerpo.string()) }
} catch (_: Exception) {
    // Cuerpo que no es un ApiError (un proxy, HTML) o que no se pudo leer: quien llama lo trata
    // como error inesperado.
    null
}
