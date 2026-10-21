package com.glasser.android.core.network.auth

import com.glasser.android.core.datastore.SesionGuardada
import com.glasser.android.core.datastore.UsuarioGuardado
import com.glasser.android.core.network.auth.dto.AuthResponseDto
import com.glasser.android.core.network.auth.dto.UsuarioDto

fun AuthResponseDto.toSesionGuardada(): SesionGuardada = SesionGuardada(
    accessToken = accessToken,
    refreshToken = refreshToken,
    usuario = usuario.toUsuarioGuardado(),
)

fun UsuarioDto.toUsuarioGuardado(): UsuarioGuardado = UsuarioGuardado(
    id = id,
    nombre = nombre,
    email = email,
    rol = rol,
    coachId = coachId,
    alumnoId = alumnoId,
)
