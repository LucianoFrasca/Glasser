package com.glasser.android.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.SesionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Login del coach (a futuro, también del alumno) contra [SesionRepository.login]. Solo depende del
 * repositorio de dominio: no conoce Retrofit, DataStore ni Context. La navegación tras un login
 * exitoso no la dispara este ViewModel: la decide quien observa [SesionRepository.sesionActual]
 * en el grafo de navegación raíz, porque `login()` ya deja la sesión guardada.
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val sesionRepository: SesionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                emailFormatoInvalido = !esFormatoDeEmailValido(value),
                error = null,
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, error = null) }
    }

    fun onIngresarClick() {
        val estado = _uiState.value
        if (!estado.puedeEnviar) return

        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            sesionRepository.login(estado.email.trim(), estado.password)
                .onFailure { error ->
                    _uiState.update { it.copy(loading = false, error = error.aLoginError()) }
                }
            // En éxito no hace falta tocar el estado: el grafo de navegación raíz reacciona a la
            // sesión recién guardada y reemplaza esta pantalla.
        }
    }

    private fun Throwable.aLoginError(): LoginError = when (this) {
        is ErrorDeSesion.CredencialesInvalidas -> LoginError.Credenciales
        is ErrorDeSesion.SinConexion -> LoginError.Red
        is ErrorDeSesion.SesionVencida, is ErrorDeSesion.Inesperado -> LoginError.Servidor
        else -> LoginError.Servidor
    }
}
