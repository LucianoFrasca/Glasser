package com.glasser.android.core.network.auth

import com.glasser.android.core.network.auth.dto.UsuarioDto
import retrofit2.http.GET

/** Endpoints autenticados de auth. Se sirven con el cliente que agrega el token y lo renueva. */
interface MeApi {

    /** 200 con el usuario del token, o 401 `NO_AUTENTICADO` si no se pudo renovar la sesión. */
    @GET("api/me")
    suspend fun me(): UsuarioDto
}
