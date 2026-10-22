package com.glasser.android.feature.rutinas.data

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Endpoints del catálogo de ejercicios (D-30). Son de solo lectura y los lee tanto el coach como el
 * alumno. Se sirven con el cliente autenticado.
 */
interface EjercicioApi {

    @GET("api/grupos-musculares")
    suspend fun gruposMusculares(): List<GrupoMuscularDto>

    /**
     * Página del catálogo (D-32). [page] va de 0 a [PAGINA_MAXIMA] y [size] de 1 a [TAMANIO_MAXIMO]:
     * fuera de esos rangos el backend responde 400, no acota. [q] y [grupoMuscularId] son opcionales;
     * con `null` Retrofit no manda el parámetro.
     */
    @GET("api/ejercicios")
    suspend fun ejercicios(
        @Query("q") q: String? = null,
        @Query("grupoMuscularId") grupoMuscularId: String? = null,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): EjerciciosPaginaDto

    companion object {
        /** Última página que acepta el backend (`EjercicioService.PAGINA_MAXIMA`). */
        const val PAGINA_MAXIMA = 1_000

        /** Máximo de ejercicios por página que acepta el backend (`EjercicioService.TAMANIO_MAXIMO`). */
        const val TAMANIO_MAXIMO = 50
    }
}
