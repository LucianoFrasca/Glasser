package com.glasser.android.feature.alumnos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.auth.domain.SesionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ConsentimientoEvento {
    /** El alumno ya aceptó o acaba de aceptar: navegar a AlumnoHoy. */
    data object NavegaAHoy : ConsentimientoEvento
    data object CerroSesion : ConsentimientoEvento
}

/**
 * ViewModel de la pantalla de consentimiento del alumno.
 *
 * Observa `consentimientoAceptado()`, que sale de Room (D-61): mientras sea `false` muestra la pantalla
 * y, en cuanto es `true`, emite [ConsentimientoEvento.NavegaAHoy] una sola vez. Cubre los dos casos con
 * el mismo camino: al reabrir la app con el consentimiento ya aceptado navega sin mostrar la pantalla, y
 * al aceptar navega en cuanto la escritura local quedó hecha, sin esperar a la red (reglas 1 y 2 de
 * CLAUDE.md).
 */
@HiltViewModel
class ConsentimientoViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
    private val sesionRepository: SesionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConsentimientoUiState())
    val uiState: StateFlow<ConsentimientoUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<ConsentimientoEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    init {
        viewModelScope.launch {
            alumnoRepository.consentimientoAceptado()
                .onEach { aceptado -> if (!aceptado) _uiState.update { it.copy(cargando = false) } }
                .first { it }
            _eventos.send(ConsentimientoEvento.NavegaAHoy)
        }
    }

    fun onAceptar() {
        if (_uiState.value.aceptando) return
        viewModelScope.launch {
            _uiState.update { it.copy(aceptando = true, error = null) }
            alumnoRepository.aceptarConsentimiento().fold(
                // La navegación la dispara `consentimientoAceptado()` al ver la marca local: así no hay
                // dos caminos que naveguen.
                onSuccess = { _uiState.update { it.copy(aceptando = false) } },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(aceptando = false, error = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado())
                    }
                },
            )
        }
    }

    fun onCerrarSesion() {
        viewModelScope.launch {
            sesionRepository.logout()
            _eventos.send(ConsentimientoEvento.CerroSesion)
        }
    }

    fun onAbrirDialogoTextoCompleto() {
        _uiState.update { it.copy(mostrarDialogoTextoCompleto = true) }
    }

    fun onCerrarDialogoTextoCompleto() {
        _uiState.update { it.copy(mostrarDialogoTextoCompleto = false) }
    }
}
