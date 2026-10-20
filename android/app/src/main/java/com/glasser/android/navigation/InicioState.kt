package com.glasser.android.navigation

import com.glasser.android.feature.auth.domain.Sesion

/** Qué mostrar según la sesión actual, para decidir la navegación raíz. */
internal sealed interface InicioState {
    /** Todavía no llegó la primera emisión de `sesionActual()`. */
    data object Cargando : InicioState

    /** No hay sesión: hay que estar (o volver) a Login. */
    data object SinSesion : InicioState

    /** Hay sesión: hay que estar (o ir) al destino post-login. */
    data class ConSesion(val sesion: Sesion) : InicioState
}
