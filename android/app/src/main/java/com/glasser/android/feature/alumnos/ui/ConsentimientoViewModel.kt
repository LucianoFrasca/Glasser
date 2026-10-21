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
 * Si el alumno ya aceptó (consentimientoEn != null en Room), emite [ConsentimientoEvento.NavegaAHoy]
 * de inmediato sin mostrar la pantalla. Esta es la razón por la que la lectura se hace de Room
 * y no de la red: funciona offline y es instantánea (regla 1 + regla 2 de CLAUDE.md).
 *
 * Al aceptar: llama `aceptarConsentimiento()` que escribe en Room y en el outbox en la misma
 * transacción. La navegación a AlumnoHoy avanza en cuanto Room confirma la escritura local,
 * sin esperar a la red.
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
        observarAlumnoActual()
    }

    private fun observarAlumnoActual() {
        viewModelScope.launch {
            alumnoRepository.alumnoActual().collect { alumno ->
                if (alumno != null && alumno.consentimientoEn != null) {
                    // Ya aceptó: redirigir automáticamente sin mostrar la pantalla
                    _eventos.send(ConsentimientoEvento.NavegaAHoy)
                } else {
                    _uiState.update {
                        it.copy(
                            cargando = false,
                            alumnoNombre = alumno?.nombre,
                        )
                    }
                }
            }
        }
    }

    fun onAceptar() {
        if (_uiState.value.aceptando) return
        viewModelScope.launch {
            _uiState.update { it.copy(aceptando = true, error = null) }
            alumnoRepository.aceptarConsentimiento().fold(
                onSuccess = {
                    // La escritura local ya está hecha; Room emitirá el cambio y el `observarAlumnoActual`
                    // detectará consentimientoEn != null y emitirá NavegaAHoy. No navegamos acá
                    // para no tener dos navegaciones.
                    _uiState.update { it.copy(aceptando = false) }
                },
                onFailure = { error ->
                    // Si la red falla pero Room ya tiene el consentimiento guardado (caso offline),
                    // el Flow de alumnoActual emitirá el cambio y navegará igual.
                    val errorDeAlumno = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado()
                    // Solo mostramos error si no es SinConexion (offline first: ya funcionó)
                    _uiState.update {
                        it.copy(
                            aceptando = false,
                            error = if (errorDeAlumno is ErrorDeAlumno.SinConexion) null else errorDeAlumno,
                        )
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
