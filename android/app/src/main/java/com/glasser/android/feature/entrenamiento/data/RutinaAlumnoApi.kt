package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.feature.rutinas.data.RutinaDto
import retrofit2.Response
import retrofit2.http.GET

/**
 * Rutina del propio alumno (`RutinaAlumnoController`). Se sirve con el cliente autenticado; el
 * alumnoId sale del JWT, nunca de la URL. Devuelve el mismo `RutinaResponse` que ve el coach.
 */
interface RutinaAlumnoApi {

    /**
     * Versión vigente. Se declara como [Response] porque el `204` sin cuerpo (todavía no tiene rutina,
     * D-40) no es un error: en ese caso `body()` es `null`. Un código no exitoso no tira excepción:
     * lo traduce quien llama.
     */
    @GET("api/alumno/rutina")
    suspend fun vigente(): Response<RutinaDto>
}
