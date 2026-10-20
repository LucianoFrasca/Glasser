package com.glasser.android.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.SesionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Única fuente de verdad de la navegación raíz: observa [SesionRepository.sesionActual] y decide
 * si hay que estar en Login o en el destino post-login. Cuando el `Flow` pasa de sesión a `null`
 * (logout o sesión vencida), [GlasserNavHost] reacciona solo, sin que el usuario reinicie la app.
 */
@HiltViewModel
class SesionNavViewModel @Inject constructor(
    sesionRepository: SesionRepository,
) : ViewModel() {

    internal val estado: StateFlow<InicioState> = sesionRepository.sesionActual()
        .map { sesion ->
            if (sesion != null) InicioState.ConSesion(sesion) else InicioState.SinSesion
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = InicioState.Cargando,
        )
}
