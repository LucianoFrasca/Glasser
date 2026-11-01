package com.glasser.android.feature.progreso.data

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * Peso y fotos del propio alumno (`RegistroPesoAlumnoController` y `FotoProgresoAlumnoController`, parte
 * 13a), con el cliente autenticado. El alumnoId nunca viaja: sale del JWT. Las altas devuelven `Unit` aunque
 * el 2xx trae el recurso: la cola solo necesita saber que fue 2xx, y parsearlo podría dejar en ERROR una
 * fila que el backend sí guardó (D-78). Un código no exitoso tira `HttpException`, salvo donde se declara
 * [Response] porque quien llama traduce el código.
 */
interface ProgresoApi {

    /** Alta o reemplazo del peso de [fecha] (D-114): 201 si el día no tenía, 200 si ya tenía. Solo la llama la cola. */
    @PUT("api/alumno/registros-peso/{fecha}")
    suspend fun registrarPeso(@Path("fecha") fecha: String, @Body cuerpo: RegistrarPesoRequestDto)

    /** Pesos de [desde] a [hasta] (ISO, inclusive; hasta 366 días), ordenados por fecha. */
    @GET("api/alumno/registros-peso")
    suspend fun pesos(@Query("desde") desde: String, @Query("hasta") hasta: String): List<RegistroPesoResponseDto>

    /** `204`, o `404` si ese día no tiene peso (un borrado repetido también lo recibe, D-121). */
    @DELETE("api/alumno/registros-peso/{fecha}")
    suspend fun borrarPeso(@Path("fecha") fecha: String): Response<Unit>

    /**
     * Subida idempotente por [id] (D-116): 201 al crear, 200 si ya existía. [archivo] es la parte `archivo`
     * (JPEG) y [fecha], el campo `fecha` en texto plano. Los dos cuerpos tienen largo conocido, así el
     * multipart sale con `Content-Length` y no chunked (el backend responde 411 sin él, D-113). Solo la llama
     * la cola.
     */
    @Multipart
    @PUT("api/alumno/fotos-progreso/{id}")
    suspend fun subirFoto(
        @Path("id") id: String,
        @Part archivo: MultipartBody.Part,
        @Part("fecha") fecha: RequestBody,
    )

    /** Metadatos de las fotos del alumno (como mucho 100), la más reciente primero. */
    @GET("api/alumno/fotos-progreso")
    suspend fun fotos(): List<FotoProgresoResponseDto>

    /** El JPEG de la foto [id], sin cargarlo entero en memoria. `404` si ya no existe. */
    @Streaming
    @GET("api/alumno/fotos-progreso/{id}/archivo")
    suspend fun archivoDeFoto(@Path("id") id: String): Response<ResponseBody>

    /** `204`, o `404` si la foto no existe (un borrado repetido también lo recibe, D-121). */
    @DELETE("api/alumno/fotos-progreso/{id}")
    suspend fun borrarFoto(@Path("id") id: String): Response<Unit>
}
