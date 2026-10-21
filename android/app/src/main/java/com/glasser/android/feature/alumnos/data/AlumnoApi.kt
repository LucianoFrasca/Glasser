package com.glasser.android.feature.alumnos.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Endpoints de alumnos. Se sirven con el cliente que agrega el token y lo renueva. El coachId y el
 * alumnoId salen siempre del JWT: nunca viajan en la URL ni en el cuerpo.
 */
interface AlumnoApi {

    @GET("api/alumnos")
    suspend fun listar(): List<AlumnoDto>

    @POST("api/alumnos")
    suspend fun alta(@Body request: AltaAlumnoRequestDto): AltaAlumnoResponseDto

    @GET("api/alumnos/{id}")
    suspend fun detalle(@Path("id") id: String): AlumnoDto

    @PATCH("api/alumnos/{id}")
    suspend fun editar(@Path("id") id: String, @Body request: EditarAlumnoRequestDto): AlumnoDto

    @POST("api/alumnos/{id}/pausa")
    suspend fun pausar(@Path("id") id: String): AlumnoDto

    @POST("api/alumnos/{id}/reactivar")
    suspend fun reactivar(@Path("id") id: String): AlumnoDto

    @DELETE("api/alumnos/{id}")
    suspend fun baja(@Path("id") id: String)

    @POST("api/alumno/consentimiento")
    suspend fun aceptarConsentimiento(@Body request: ConsentimientoRequestDto): AlumnoDto
}
