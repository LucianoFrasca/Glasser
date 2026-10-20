package com.glasser.android.core.network.auth

import com.glasser.android.core.network.auth.dto.AuthResponseDto
import com.glasser.android.core.network.auth.dto.LoginRequestDto
import com.glasser.android.core.network.auth.dto.RefreshRequestDto
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Endpoints públicos de auth. Se sirven con el cliente HTTP sin token ni refresh automático.
 * Un error no exitoso llega como `retrofit2.HttpException`.
 */
interface AuthApi {

    /** 200, o 401 `CREDENCIALES_INVALIDAS`, o 400 `VALIDACION`. */
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequestDto): AuthResponseDto

    /** 200 con un par nuevo (el refresh enviado queda revocado), o 401 `SESION_INVALIDA`. */
    @POST("api/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequestDto): AuthResponseDto

    /** 204 siempre que el cuerpo sea válido: revoca el refresh enviado si seguía vigente. */
    @POST("api/auth/logout")
    suspend fun logout(@Body request: RefreshRequestDto)
}
