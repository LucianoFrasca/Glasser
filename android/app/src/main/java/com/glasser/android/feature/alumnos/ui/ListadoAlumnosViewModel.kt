package com.glasser.android.feature.alumnos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel del listado de alumnos del coach. Sincroniza al iniciarse (con la red), pero la
 * lista se lee siempre de Room (regla 1 de CLAUDE.md). El filtrado es en el cliente.
 */
@HiltViewModel
class ListadoAlumnosViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ListadoAlumnosUiState())
    val uiState: StateFlow<ListadoAlumnosUiState> = _uiState.asStateFlow()

    init {
        observarAlumnos()
        sincronizar()
    }

    private fun observarAlumnos() {
        viewModelScope.launch {
            alumnoRepository.alumnos().collect { lista ->
                _uiState.update { it.copy(lista = lista, cargando = false) }
            }
        }
    }

    private fun sincronizar() {
        viewModelScope.launch {
            alumnoRepository.sincronizar().onFailure { error ->
                val errorDeAlumno = error as? ErrorDeAlumno ?: ErrorDeAlumno.Inesperado()
                _uiState.update { it.copy(errorSincro = errorDeAlumno) }
            }
        }
    }

    fun onBusquedaChange(valor: String) {
        _uiState.update { it.copy(filtroBusqueda = valor) }
    }

    fun onFiltroEstadoChange(estado: EstadoAlumno?) {
        _uiState.update { it.copy(filtroEstado = estado) }
    }

    fun onReintentarSincro() {
        _uiState.update { it.copy(errorSincro = null) }
        sincronizar()
    }
}
