package com.glasser.android.feature.engagement.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Engagement del alumno (`EngagementAlumnoController`) y del coach (`TableroCoachController`,
 * `AlertaCoachController`, `ResumenSemanalCoachController`), parte 15a, con el cliente autenticado. El
 * alumnoId del alumno y el coachId nunca viajan: salen del JWT. Un código no exitoso tira `HttpException`,
 * salvo donde se declara [Response] porque el `204` sin cuerpo es una respuesta válida.
 */
interface EngagementApi {

    /** Racha del alumno, con los días cortados en su zona horaria (D-157). */
    @GET("api/alumno/engagement/racha")
    suspend fun racha(): RachaResponseDto

    /** `204`, o `400` si la zona no existe (D-156). */
    @PUT("api/alumno/zona-horaria")
    suspend fun cambiarZonaHoraria(@Body cuerpo: ZonaHorariaRequestDto)

    /**
     * Resumen propio de la semana que empieza el lunes [semana] (`AAAA-MM-DD`), o de la última cerrada si es
     * `null` (D-163). `204` si esa semana no tiene resumen; `409` `CONSENTIMIENTO_REQUERIDO` sin consentimiento.
     */
    @GET("api/alumno/engagement/resumen-semanal")
    suspend fun resumenPropio(@Query("semana") semana: String?): Response<ResumenSemanalResponseDto>

    /** Una fila por alumno activo con consentimiento, por nombre. Leerlo genera las alertas (D-159). */
    @GET("api/coach/tablero")
    suspend fun tablero(): List<AlumnoTableroResponseDto>

    /** Las últimas 100 alertas del alumno, de la más nueva a la más vieja. `404` si es ajeno (D-161). */
    @GET("api/alumnos/{alumnoId}/alertas")
    suspend fun alertas(@Path("alumnoId") alumnoId: String): List<AlertaResponseDto>

    /** Idempotente: `200` con la alerta vista aunque ya lo estuviera; `404` si es ajena (D-161, D-162). */
    @POST("api/alumnos/{alumnoId}/alertas/{alertaId}/vista")
    suspend fun marcarVista(@Path("alumnoId") alumnoId: String, @Path("alertaId") alertaId: String): AlertaResponseDto

    /** Como [resumenPropio], para un alumno del coach: `404` si es ajeno, pausado o sin consentimiento (D-163). */
    @GET("api/alumnos/{alumnoId}/resumen-semanal")
    suspend fun resumenDeAlumno(
        @Path("alumnoId") alumnoId: String,
        @Query("semana") semana: String?,
    ): Response<ResumenSemanalResponseDto>
}
