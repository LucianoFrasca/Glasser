package com.glasser.android.feature.engagement.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Le dice a la tarjeta "Alertas" del detalle del alumno cuántas alertas abiertas tiene, leyendo el tablero ya cacheado:
 * no hace ninguna llamada extra solo para el contador (engagement.md 4.5). Si el alumno no está en el tablero, el
 * número es `null` y la tarjeta no dibuja el chip.
 */
@HiltViewModel
class EntradaEngagementViewModel @Inject constructor(
    coach: EngagementCoachRepository,
) : ViewModel() {

    private val alumnoId = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val alertasAbiertas: StateFlow<Int?> = alumnoId.flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            coach.observarTablero().map { tablero ->
                tablero?.alumnos?.firstOrNull { it.alumnoId == id }?.alertasAbiertas?.size
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Fija el alumno del detalle. */
    fun iniciar(id: String) {
        alumnoId.value = id
    }
}
