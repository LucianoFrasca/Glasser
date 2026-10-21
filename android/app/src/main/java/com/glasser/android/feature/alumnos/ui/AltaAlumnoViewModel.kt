package com.glasser.android.feature.alumnos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AltaAlumnoEvento {
    /** Alta exitosa: navegar a la pantalla de confirmación. */
    data object NavegaAConfirmacion : AltaAlumnoEvento
}

/**
 * ViewModel de alta e invitación de alumno. Valida en el cliente antes de llamar a la red.
 * El [AltaAlumnoResult] queda guardado en este ViewModel para que [ConfirmacionAltaScreen] lo lea
 * sin pasar datos por el grafo de navegación.
 */
@HiltViewModel
class AltaAlumnoViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AltaAlumnoUiState())
    val uiState: StateFlow<AltaAlumnoUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<AltaAlumnoEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    fun onNombreChange(valor: String) {
        _uiState.update { it.copy(nombre = valor, errorNombre = false, errorGeneral = null) }
    }

    fun onEmailChange(valor: String) {
        _uiState.update {
            it.copy(
                email = valor,
                errorEmailVacio = false,
                errorEmailFormato = false,
                errorEmailEnUso = false,
                errorGeneral = null,
            )
        }
    }

    fun onRestriccionesChange(valor: String) {
        _uiState.update { it.copy(restriccionesSalud = valor) }
    }

    fun onInvitarClick() {
        val estado = _uiState.value
        if (estado.enviando) return

        // Validación en el cliente antes de ir a la red
        var hayError = false
        if (estado.nombre.isBlank()) {
            _uiState.update { it.copy(errorNombre = true) }
            hayError = true
        }
        if (estado.email.isBlank()) {
            _uiState.update { it.copy(errorEmailVacio = true) }
            hayError = true
        } else if (!esEmailValido(estado.email.trim())) {
            _uiState.update { it.copy(errorEmailFormato = true) }
            hayError = true
        }
        if (hayError) return

        viewModelScope.launch {
            _uiState.update { it.copy(enviando = true, errorGeneral = null, sinConexion = false) }
            alumnoRepository.altaEInvitacion(
                nombre = estado.nombre.trim(),
                email = estado.email.trim(),
                restriccionesSalud = estado.restriccionesSalud.takeIf { it.isNotBlank() },
            ).fold(
                onSuccess = { resultado ->
                    _uiState.update { it.copy(enviando = false, altaExitosa = resultado) }
                    _eventos.send(AltaAlumnoEvento.NavegaAConfirmacion)
                },
                onFailure = { error ->
                    val errorDeAlumno = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado()
                    _uiState.update {
                        it.copy(
                            enviando = false,
                            errorEmailEnUso = errorDeAlumno is ErrorDeAlumno.EmailEnUso,
                            sinConexion = errorDeAlumno is ErrorDeAlumno.SinConexion,
                            errorGeneral = when (errorDeAlumno) {
                                is ErrorDeAlumno.EmailEnUso, is ErrorDeAlumno.SinConexion -> null
                                else -> errorDeAlumno
                            },
                        )
                    }
                },
            )
        }
    }

    /** El resultado del alta para que [ConfirmacionAltaScreen] lo consuma. Nunca es null cuando se navega a confirmación. */
    fun altaExitosa(): AltaAlumnoResult? = _uiState.value.altaExitosa
}

private val EMAIL_REGEX = Regex("^[\\w.+%-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\$")

internal fun esEmailValido(email: String): Boolean = EMAIL_REGEX.matches(email)
