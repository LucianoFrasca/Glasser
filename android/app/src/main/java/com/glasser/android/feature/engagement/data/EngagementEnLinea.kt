package com.glasser.android.feature.engagement.data

import com.glasser.android.core.network.apiError
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import java.io.IOException
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response

/**
 * Corre [bloque], que llama a la red, y traduce sus fallos a [ErrorDeEngagement]: sin red, `SinConexion`;
 * `404`, `NoEncontrado`; `409` `CONSENTIMIENTO_REQUERIDO`, `SinConsentimiento`; cualquier otro código o una
 * respuesta que no se puede interpretar, `Inesperado`. Del cuerpo de error solo se lee el `codigo`.
 */
internal suspend fun <T> enLinea(json: Json, bloque: suspend () -> T): Result<T> = try {
    Result.success(bloque())
} catch (e: ErrorDeEngagement) {
    Result.failure(e)
} catch (_: IOException) {
    Result.failure(ErrorDeEngagement.SinConexion())
} catch (e: HttpException) {
    Result.failure(
        when {
            e.code() == NO_ENCONTRADO -> ErrorDeEngagement.NoEncontrado()
            e.code() == CONFLICTO && e.apiError(json)?.codigo == CODIGO_CONSENTIMIENTO_REQUERIDO ->
                ErrorDeEngagement.SinConsentimiento()
            else -> ErrorDeEngagement.Inesperado()
        },
    )
} catch (_: IllegalArgumentException) {
    // También `SerializationException`: una respuesta ilegible, un id que no es UUID o un enum desconocido.
    Result.failure(ErrorDeEngagement.Inesperado())
} catch (_: DateTimeParseException) {
    Result.failure(ErrorDeEngagement.Inesperado())
}

/**
 * El cuerpo de un resumen semanal, o `null` si el backend respondió `204` (esa semana no tiene resumen). Un
 * código no exitoso tira `HttpException`, que traduce [enLinea].
 */
internal fun Response<ResumenSemanalResponseDto>.resumenOSinContenido(): ResumenSemanalResponseDto? {
    if (code() == SIN_CONTENIDO) return null
    if (!isSuccessful) throw HttpException(this)
    return body() ?: throw ErrorDeEngagement.Inesperado()
}

private const val SIN_CONTENIDO = 204
private const val NO_ENCONTRADO = 404
private const val CONFLICTO = 409
private const val CODIGO_CONSENTIMIENTO_REQUERIDO = "CONSENTIMIENTO_REQUERIDO"
