package com.glasser.android.feature.nutricion.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Plan de alimentación de un alumno, visto por su coach (`PlanAlimentacionCoachController`). Se sirve con el
 * cliente autenticado; el coachId sale del JWT, nunca de la URL ni del cuerpo.
 */
interface PlanAlimentacionCoachApi {

    /**
     * Versión vigente. Se declara como [Response] porque el `204` sin cuerpo (el alumno todavía no tiene plan) no
     * es un error. Un código no exitoso no tira excepción: lo traduce quien llama.
     */
    @GET("api/alumnos/{alumnoId}/plan-alimentacion")
    suspend fun vigente(@Path("alumnoId") alumnoId: String): Response<PlanAlimentacionDto>

    /** Guarda el plan completo como una versión nueva y la devuelve. Un código no exitoso tira `HttpException`. */
    @PUT("api/alumnos/{alumnoId}/plan-alimentacion")
    suspend fun guardar(
        @Path("alumnoId") alumnoId: String,
        @Body cuerpo: GuardarPlanAlimentacionRequestDto,
    ): PlanAlimentacionDto
}
