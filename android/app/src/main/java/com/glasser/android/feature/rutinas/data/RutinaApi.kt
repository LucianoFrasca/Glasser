package com.glasser.android.feature.rutinas.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Rutina de un alumno, vista por su coach (`RutinaCoachController`). Se sirve con el cliente
 * autenticado; el coachId sale del JWT, nunca de la URL ni del cuerpo.
 */
interface RutinaApi {

    /**
     * Versión vigente. Se declara como [Response] porque el `204` sin cuerpo (el alumno todavía no
     * tiene rutina, D-40) no es un error: en ese caso `body()` es `null`. Un código no exitoso no
     * tira excepción: lo traduce quien llama.
     */
    @GET("api/alumnos/{alumnoId}/rutina")
    suspend fun vigente(@Path("alumnoId") alumnoId: String): Response<RutinaDto>

    /** Guarda la rutina completa como una versión nueva y la devuelve (D-38). */
    @PUT("api/alumnos/{alumnoId}/rutina")
    suspend fun guardar(
        @Path("alumnoId") alumnoId: String,
        @Body request: GuardarRutinaRequestDto,
    ): RutinaDto
}
