package com.glasser.android.feature.auth.data

import com.glasser.android.core.datastore.UsuarioGuardado
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion

/** `null` si el rol no es uno que la app conozca. */
fun UsuarioGuardado.toSesion(): Sesion? {
    val rol = Rol.entries.firstOrNull { it.name == rol } ?: return null
    return Sesion(
        id = id,
        nombre = nombre,
        email = email,
        rol = rol,
        coachId = coachId,
    )
}
