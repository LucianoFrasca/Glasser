package com.glasser.android.feature.progreso.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel de Nueva foto. La cámara y la galería viven en la pantalla (dependen de Android) y le pasan a
 * [onFotoElegida] la `content://` de la foto; acá se confirma y se guarda con la fecha de hoy. Guardar comprime y
 * escribe en el celular y en la cola sin esperar a la red. Un segundo toque mientras se guarda no hace nada y el
 * tope de 100 fotos se avisa antes de intentar. Nunca se loguean rutas ni nombres de archivo.
 */
@HiltViewModel
class NuevaFotoViewModel @Inject constructor(
    private val repositorio: ProgresoRepository,
    private val conectividad: Conectividad,
    private val reloj: () -> Instant,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NuevaFotoUiState(hoy = hoy()))
    val uiState: StateFlow<NuevaFotoUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<EventoDeNuevaFoto>(Channel.BUFFERED)

    /** El guardado exitoso, una sola vez. */
    val eventos: Flow<EventoDeNuevaFoto> = _eventos.receiveAsFlow()

    init {
        viewModelScope.launch {
            repositorio.observarFotos().collect { fotos -> _uiState.update { it.copy(fotosGuardadas = fotos.size) } }
        }
        viewModelScope.launch {
            repositorio.observarConsentimiento().collect { aceptado -> _uiState.update { it.copy(sinConsentimiento = !aceptado) } }
        }
    }

    /** Sacó o eligió una foto: pasa a la vista previa. [uri] es una `content://`. */
    fun onFotoElegida(uri: String) {
        if (_uiState.value.guardando || _uiState.value.sinConsentimiento) return
        _uiState.update { it.copy(foto = uri, error = null) }
    }

    /** "Sacar otra": vuelve a la cámara. No hace nada mientras se guarda. */
    fun onSacarOtra() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(foto = null, error = null) }
    }

    /** "Usar esta foto". */
    fun onUsarFoto() {
        val estado = _uiState.value
        val uri = estado.foto
        if (uri == null || !estado.puedeUsarla) return
        _uiState.update { it.copy(guardando = true, error = null, hoy = hoy()) }
        viewModelScope.launch {
            val resultado = repositorio.guardarFoto(hoy(), uri)
            val falla = resultado.exceptionOrNull()
            if (falla == null) {
                // Queda en "guardando": la pantalla se cierra al recibirlo y no hay nada más que tocar.
                _eventos.send(EventoDeNuevaFoto.Guardada(sinConexion = !conectividad.hayConexion()))
            } else {
                _uiState.update { it.copy(guardando = false, error = falla.comoErrorDeFoto()) }
            }
        }
    }

    private fun Throwable.comoErrorDeFoto(): ErrorDeFoto = when (this) {
        is ErrorDeProgreso.LimiteDeFotos -> ErrorDeFoto.LIMITE
        is ErrorDeProgreso.FotoDemasiadoGrande -> ErrorDeFoto.DEMASIADO_PESADA
        is ErrorDeProgreso.NoSePudoGuardar -> ErrorDeFoto.SIN_ESPACIO
        is ErrorDeProgreso.ImagenIlegible -> ErrorDeFoto.ILEGIBLE
        else -> ErrorDeFoto.NO_SE_PUDO_GUARDAR
    }

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()
}
