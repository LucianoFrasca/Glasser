package com.glasser.android.feature.nutricion.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/*
 * APIs de la nutrición del alumno, con el cliente autenticado. El alumnoId y el usuario nunca viajan en
 * la URL ni en el cuerpo: salen del JWT.
 */

/** Plan del propio alumno (`PlanAlimentacionAlumnoController`, D-71). */
interface PlanAlimentacionAlumnoApi {

    /**
     * Versión vigente. Se declara como [Response] porque el `204` sin cuerpo (todavía no tiene plan) no
     * es un error. Un código no exitoso no tira excepción: lo traduce quien llama.
     */
    @GET("api/alumno/plan-alimentacion")
    suspend fun vigente(): Response<PlanAlimentacionDto>
}

/** Base de alimentos (`AlimentoController`, D-52). */
interface AlimentoApi {

    /** Búsqueda por nombre o marca: 50 por página, [pagina] de 0 a 1000 y [q] de hasta 100 caracteres. */
    @GET("api/alimentos")
    suspend fun buscar(@Query("q") q: String, @Query("pagina") pagina: Int): AlimentosPaginaDto

    /**
     * Alimento por código de barras (8 a 14 dígitos). Como [Response] porque el `404` (código desconocido)
     * es un resultado esperado, no una falla.
     */
    @GET("api/alimentos/codigo-barras/{codigo}")
    suspend fun porCodigoDeBarras(@Path("codigo") codigo: String): Response<AlimentoDto>

    /**
     * Carga manual (`201`): el alimento queda privado de quien lo crea, que sale del token. No es
     * idempotente, así que no pasa por la cola. Un código no exitoso tira `HttpException`; el `400` de un
     * código de barras repetido trae un `ApiError` `VALIDACION` sin detalles por campo.
     */
    @POST("api/alimentos")
    suspend fun crear(@Body cuerpo: CrearAlimentoRequestDto): AlimentoDto
}

/**
 * Registro de comidas del alumno (`RegistroComidaAlumnoController`, D-101). Solo la llama la cola de
 * salida. Idempotente por el id del dispositivo: 201 la primera vez, 200 si ya existía. Devuelve `Unit`
 * aunque el 2xx trae el registro: la cola solo necesita saber que fue 2xx, y parsearlo podría dejar en
 * ERROR una fila que el backend sí guardó (D-78). Un código no exitoso tira `HttpException`.
 */
interface RegistroComidaApi {

    @POST("api/alumno/registros-comida")
    suspend fun registrar(@Body cuerpo: RegistrarComidaRequestDto)
}
