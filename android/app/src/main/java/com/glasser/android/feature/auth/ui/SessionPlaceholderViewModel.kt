package com.glasser.android.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.SesionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Pantalla transitoria post-login (parte 5): se reemplaza en la parte 6 por el panel del coach y
 * en la parte 10 por la pantalla Hoy del alumno (`docs/diseno/auth.md`). Los datos que muestra
 * llegan del grafo raíz, que ya observa la sesión local.
 *
 * Al abrirse valida la sesión contra el servidor sin bloquear la pantalla: si el backend la
 * revocó, la sesión se cierra sola y el grafo vuelve a Login; si cambiaron los datos del usuario,
 * se actualizan. Sin red no pasa nada (offline first).
 */
@HiltViewModel
class SessionPlaceholderViewModel @Inject constructor(
    private val sesionRepository: SesionRepository,
) : ViewModel() {

    init {
        viewModelScope.launch { sesionRepository.sincronizarUsuario() }
    }

    fun onCerrarSesionClick() {
        viewModelScope.launch { sesionRepository.logout() }
    }
}
