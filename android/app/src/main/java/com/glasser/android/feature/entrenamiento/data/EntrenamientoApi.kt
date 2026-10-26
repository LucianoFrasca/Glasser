package com.glasser.android.feature.entrenamiento.data

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Entrenamientos del propio alumno (`EntrenamientoAlumnoController`, parte 9, D-44). Se sirve con el
 * cliente autenticado; el alumnoId sale del JWT, nunca de la URL. Las tres escrituras son idempotentes
 * por el id que genera el dispositivo (201 la primera vez, 200 si ya existía) y solo las llama la cola
 * de salida.
 *
 * Los 2xx traen el recurso en el cuerpo, pero los métodos devuelven `Unit` y Retrofit lo descarta:
 * la cola no lo usa, y si lo parseara, una respuesta exitosa que no se pudiera leer dejaría la fila en
 * ERROR aunque el backend la aceptó (D-78). Un código no exitoso tira `HttpException`, que clasifica
 * `ProcesadorOutbox`.
 */
interface EntrenamientoApi {

    @POST("api/alumno/entrenamientos")
    suspend fun iniciar(@Body cuerpo: IniciarEntrenamientoRequestDto)

    @POST("api/alumno/entrenamientos/{entrenamientoId}/series")
    suspend fun registrarSerie(@Path("entrenamientoId") entrenamientoId: String, @Body cuerpo: RegistrarSerieRequestDto)

    @POST("api/alumno/entrenamientos/{entrenamientoId}/finalizar")
    suspend fun finalizar(@Path("entrenamientoId") entrenamientoId: String, @Body cuerpo: FinalizarEntrenamientoRequestDto)
}
