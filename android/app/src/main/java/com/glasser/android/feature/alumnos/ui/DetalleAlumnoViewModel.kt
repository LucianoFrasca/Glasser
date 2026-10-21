package com.glasser.android.feature.alumnos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DetalleAlumnoEvento {
    data object VolvioAlListado : DetalleAlumnoEvento
    data class MostrarSnackbar(val mensaje: String) : DetalleAlumnoEvento
}

/**
 * Lee el alumnoId de un [MutableStateFlow] externo que el NavHost gestiona
 * ([AlumnoSeleccionadoViewModel]). El ViewModel se inicializa vacío y arranca la observación
 * cuando el composable llama a [iniciarConAlumnoSeleccionado].
 *
 * Nota: la dependencia en otro ViewModel se resuelve en el composable, no por inyección de Hilt,
 * porque Hilt no inyecta ViewModels en otros ViewModels (y no hay SavedStateHandle disponible sin
 * argumento en la ruta). El composable llama a [iniciarConAlumnoSeleccionado] en el primer efecto.
 */
@HiltViewModel
class DetalleAlumnoViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetalleAlumnoUiState())
    val uiState: StateFlow<DetalleAlumnoUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<DetalleAlumnoEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    private val alumnoIdFlow = MutableStateFlow<String?>(null)

    /** Llamar una vez desde el composable con el ViewModel compartido del NavHost. */
    fun iniciarConAlumnoSeleccionado(alumnoSeleccionadoViewModel: AlumnoSeleccionadoViewModel) {
        if (alumnoIdFlow.value != null) return // ya inicializado
        viewModelScope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            alumnoSeleccionadoViewModel.alumnoId
                .collect { id -> alumnoIdFlow.value = id }
        }
        observarAlumno()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observarAlumno() {
        viewModelScope.launch {
            alumnoIdFlow
                .filterNotNull()
                .flatMapLatest { id -> alumnoRepository.alumno(id) }
                .collect { alumno ->
                    _uiState.update { estado ->
                        estado.copy(
                            alumno = alumno,
                            cargando = false,
                            error = if (alumno == null) ErrorDeAlumno.NoEncontrado() else null,
                            restriccionesEditadas = if (estado.restriccionesEditadas == null) {
                                alumno?.restriccionesSalud ?: ""
                            } else {
                                estado.restriccionesEditadas
                            },
                        )
                    }
                }
        }
    }

    fun onRestriccionesChange(valor: String) {
        _uiState.update { it.copy(restriccionesEditadas = valor, errorGuardado = null) }
    }

    fun onGuardar() {
        val estado = _uiState.value
        val alumno = estado.alumno ?: return
        if (!estado.hayRestriccionesEditadas || estado.guardando) return
        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true, errorGuardado = null) }
            alumnoRepository.editar(
                id = alumno.id,
                restriccionesSalud = estado.restriccionesEditadas?.takeIf { it.isNotBlank() },
            ).fold(
                onSuccess = { alumnoActualizado ->
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            alumno = alumnoActualizado,
                            restriccionesEditadas = alumnoActualizado.restriccionesSalud ?: "",
                        )
                    }
                },
                onFailure = { error ->
                    val errorDeAlumno = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado()
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            errorGuardado = errorDeAlumno,
                            sinConexion = errorDeAlumno is ErrorDeAlumno.SinConexion,
                        )
                    }
                },
            )
        }
    }

    fun onPausar(mensajePausado: String) {
        val alumno = _uiState.value.alumno ?: return
        viewModelScope.launch {
            alumnoRepository.pausar(alumno.id).fold(
                onSuccess = { _eventos.send(DetalleAlumnoEvento.MostrarSnackbar(mensajePausado)) },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(sinConexion = (error as? ErrorDeAlumno) is ErrorDeAlumno.SinConexion)
                    }
                },
            )
        }
    }

    fun onReactivar(mensajeReactivado: String) {
        val alumno = _uiState.value.alumno ?: return
        viewModelScope.launch {
            alumnoRepository.reactivar(alumno.id).fold(
                onSuccess = { _eventos.send(DetalleAlumnoEvento.MostrarSnackbar(mensajeReactivado)) },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(sinConexion = (error as? ErrorDeAlumno) is ErrorDeAlumno.SinConexion)
                    }
                },
            )
        }
    }

    fun onAbrirDialogoBaja() {
        _uiState.update { it.copy(mostrarDialogoBaja = true, confirmaBaja = false) }
    }

    fun onCerrarDialogoBaja() {
        _uiState.update { it.copy(mostrarDialogoBaja = false, confirmaBaja = false) }
    }

    fun onConfirmaBajaChange(confirmado: Boolean) {
        _uiState.update { it.copy(confirmaBaja = confirmado) }
    }

    fun onConfirmarBaja() {
        val estado = _uiState.value
        val alumno = estado.alumno ?: return
        if (!estado.confirmaBaja || estado.realizandoBaja) return
        viewModelScope.launch {
            _uiState.update { it.copy(realizandoBaja = true) }
            alumnoRepository.baja(alumno.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(mostrarDialogoBaja = false, realizandoBaja = false) }
                    _eventos.send(DetalleAlumnoEvento.VolvioAlListado)
                },
                onFailure = { error ->
                    val errorDeAlumno = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado()
                    _uiState.update {
                        it.copy(
                            realizandoBaja = false,
                            mostrarDialogoBaja = false,
                            sinConexion = errorDeAlumno is ErrorDeAlumno.SinConexion,
                            errorGuardado = if (errorDeAlumno !is ErrorDeAlumno.SinConexion) errorDeAlumno else null,
                        )
                    }
                },
            )
        }
    }
}
