package com.glasser.android.feature.perfil.data

import okhttp3.ResponseBody
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Streaming

/**
 * Endpoints del alumno sobre su cuenta (RNF-29). Se sirven con el cliente autenticado. Un error no exitoso llega como
 * `retrofit2.HttpException`.
 */
interface PerfilApi {

    /**
     * 200 con el JSON de todos los datos del alumno. No se deserializa: se copia tal cual a un archivo, en streaming.
     * 401 sin sesión, 403 si es coach, 404 si el alumno ya no existe.
     */
    @Streaming
    @GET("api/alumno/exportacion")
    suspend fun exportacion(): ResponseBody

    /** 204 sin cuerpo, o 404 si la cuenta ya no existe. */
    @DELETE("api/alumno/cuenta")
    suspend fun eliminarCuenta()
}
