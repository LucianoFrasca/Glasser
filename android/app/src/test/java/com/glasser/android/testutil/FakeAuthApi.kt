package com.glasser.android.testutil

import com.glasser.android.core.network.auth.AuthApi
import com.glasser.android.core.network.auth.MeApi
import com.glasser.android.core.network.auth.dto.AuthResponseDto
import com.glasser.android.core.network.auth.dto.LoginRequestDto
import com.glasser.android.core.network.auth.dto.RefreshRequestDto
import com.glasser.android.core.network.auth.dto.UsuarioDto
import java.util.concurrent.CopyOnWriteArrayList

/** [AuthApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakeAuthApi : AuthApi {

    var alLogin: suspend (LoginRequestDto) -> AuthResponseDto = { error("login no configurado") }
    var alRefresh: suspend (RefreshRequestDto) -> AuthResponseDto = { error("refresh no configurado") }
    var alLogout: suspend (RefreshRequestDto) -> Unit = {}

    val loginsRecibidos = CopyOnWriteArrayList<LoginRequestDto>()
    val refreshRecibidos = CopyOnWriteArrayList<String>()
    val logoutsRecibidos = CopyOnWriteArrayList<String>()

    override suspend fun login(request: LoginRequestDto): AuthResponseDto {
        loginsRecibidos += request
        return alLogin(request)
    }

    override suspend fun refresh(request: RefreshRequestDto): AuthResponseDto {
        refreshRecibidos += request.refreshToken
        return alRefresh(request)
    }

    override suspend fun logout(request: RefreshRequestDto) {
        logoutsRecibidos += request.refreshToken
        alLogout(request)
    }
}

/** [MeApi] en memoria. */
class FakeMeApi : MeApi {

    var alMe: suspend () -> UsuarioDto = { error("me no configurado") }
    var llamadas = 0
        private set

    override suspend fun me(): UsuarioDto {
        llamadas++
        return alMe()
    }
}
