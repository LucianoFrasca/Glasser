package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.data.DiaRutinaDto
import com.glasser.android.feature.rutinas.data.EjercicioRutinaDto
import com.glasser.android.feature.rutinas.data.GuardarRutinaRequestDto
import com.glasser.android.feature.rutinas.data.RutinaApi
import com.glasser.android.feature.rutinas.data.RutinaDto
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

/** [RutinaApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakeRutinaApi : RutinaApi {

    var alPedirVigente: suspend (alumnoId: String) -> Response<RutinaDto> = { error("vigente no configurado") }
    var alGuardar: suspend (alumnoId: String, request: GuardarRutinaRequestDto) -> RutinaDto =
        { _, _ -> error("guardar no configurado") }

    val vigentesPedidas = CopyOnWriteArrayList<String>()
    val guardados = CopyOnWriteArrayList<Pair<String, GuardarRutinaRequestDto>>()

    override suspend fun vigente(alumnoId: String): Response<RutinaDto> {
        vigentesPedidas += alumnoId
        return alPedirVigente(alumnoId)
    }

    override suspend fun guardar(alumnoId: String, request: GuardarRutinaRequestDto): RutinaDto {
        guardados += alumnoId to request
        return alGuardar(alumnoId, request)
    }
}

/** `200` con [rutina], como lo devuelve Retrofit. */
fun respuestaOk(rutina: RutinaDto): Response<RutinaDto> = Response.success(rutina)

/** `204` sin cuerpo: Retrofit no pasa por el converter y `body()` es `null`. */
fun respuestaSinRutina(): Response<RutinaDto> = Response.success<RutinaDto>(204, null)

/** Respuesta no exitosa con un cuerpo `ApiError` sin detalles. */
fun respuestaError(codigo: Int, codigoApi: String = "ERROR"): Response<RutinaDto> = Response.error(
    codigo,
    """{"codigo":"$codigoApi","mensaje":"Mensaje del backend","detalles":[]}"""
        .toResponseBody("application/json".toMediaType()),
)

/** Lo que tira Retrofit ante un `400` con [cuerpo] como `ApiError`. */
fun errorHttpConCuerpo(codigo: Int, cuerpo: String): HttpException =
    HttpException(Response.error<Any>(codigo, cuerpo.toResponseBody("application/json".toMediaType())))

const val ID_OTRO_ALUMNO = "7c8d9e0f-1a2b-4c3d-9e4f-5a6b7c8d9e0f"
const val ID_OTRO_COACH = "1f2e3d4c-5b6a-4978-8a6b-5c4d3e2f1a0b"

fun ejercicioRutinaDto(
    id: String,
    ejercicioId: String = "e-press",
    nombre: String = "Press de banca plano con barra",
    cargaSugeridaKg: Double? = 60.5,
    nota: String? = null,
) = EjercicioRutinaDto(
    id = id,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = "Pecho",
    series = 4,
    repeticionesMin = 8,
    repeticionesMax = 12,
    descansoSegundos = 90,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = true,
    nota = nota,
)

/** Versión [version] con dos días: "Pecho" (dos ejercicios) y "Espalda" (uno). Ids con [prefijo]. */
fun rutinaDto(version: Int = 1, prefijo: String = "v1", fechaInicio: String = "2026-10-21T12:00:00Z") = RutinaDto(
    version = version,
    fechaInicio = fechaInicio,
    dias = listOf(
        DiaRutinaDto(
            id = "$prefijo-d1",
            nombre = "Pecho",
            ejercicios = listOf(
                ejercicioRutinaDto("$prefijo-e1"),
                ejercicioRutinaDto("$prefijo-e2", ejercicioId = "e-aperturas", nombre = "Aperturas", cargaSugeridaKg = null, nota = "Lento"),
            ),
        ),
        DiaRutinaDto(
            id = "$prefijo-d2",
            nombre = "Espalda",
            ejercicios = listOf(ejercicioRutinaDto("$prefijo-e3", ejercicioId = "e-remo", nombre = "Remo con barra")),
        ),
    ),
)
