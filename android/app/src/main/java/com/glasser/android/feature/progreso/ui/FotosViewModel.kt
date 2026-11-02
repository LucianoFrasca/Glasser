package com.glasser.android.feature.progreso.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Qué pasa con la descarga de una foto que está en el backend y no en el celular (progreso.md 6.4). */
enum class EstadoDeDescarga { DESCARGANDO, ERROR, SIN_CONEXION }

/**
 * Estado de la grilla completa de fotos y de la foto ampliada, que comparten este ViewModel (cada pantalla tiene el suyo).
 *
 * @property fotos de la más reciente a la más vieja, o `null` mientras Room no respondió.
 * @property descargas las fotos que se están bajando o fallaron, por id.
 * @property borrando hay un borrado en curso: se ignoran los toques repetidos.
 */
data class FotosUiState(
    val fotos: List<FotoDeProgreso>? = null,
    val descargas: Map<String, EstadoDeDescarga> = emptyMap(),
    val borrando: Boolean = false,
)

/** Avisos de una sola vez de las fotos. */
sealed interface EventoDeFotos {
    data object FotoBorrada : EventoDeFotos

    /** Borrar necesita red y no hay (D-132): no se tocó nada. */
    data object SinConexionParaBorrar : EventoDeFotos

    /** El borrado falló por otro motivo: no se tocó nada. */
    data object NoSePudoBorrar : EventoDeFotos
}

/**
 * ViewModel de la grilla completa y de la foto ampliada. Las fotos salen siempre de [ProgresoRepository] (Room). Una
 * foto sin archivo en el celular se baja bajo demanda con [onDescargar], sin repetir un pedido en curso. Borrar una foto
 * necesita red (D-132): sin ella no cambia nada y se avisa.
 */
@HiltViewModel
class FotosViewModel @Inject constructor(
    private val repositorio: ProgresoRepository,
) : ViewModel() {

    private val descargas = MutableStateFlow<Map<String, EstadoDeDescarga>>(emptyMap())
    private val borrando = MutableStateFlow(false)

    private val _eventos = Channel<EventoDeFotos>(Channel.BUFFERED)

    /** Avisos de una sola vez: el borrado salió bien o no. */
    val eventos: Flow<EventoDeFotos> = _eventos.receiveAsFlow()

    val uiState: StateFlow<FotosUiState> = combine(
        repositorio.observarFotos().catch { emit(emptyList()) },
        descargas,
        borrando,
    ) { fotos, descargas, borrando -> FotosUiState(fotos, descargas, borrando) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FotosUiState())

    /** Baja la foto [id] si no se está bajando ya. Cuando termina, Room cambia y la foto aparece sola. */
    fun onDescargar(id: String) {
        if (descargas.value[id] == EstadoDeDescarga.DESCARGANDO) return
        descargas.update { it + (id to EstadoDeDescarga.DESCARGANDO) }
        viewModelScope.launch {
            val resultado = repositorio.descargarFoto(id)
            descargas.update { actual ->
                when (resultado.exceptionOrNull()) {
                    null -> actual - id
                    // Sin red se dice la causa: reintentar tiene sentido recién cuando vuelva (progreso.md 6.4).
                    is ErrorDeProgreso.SinConexion -> actual + (id to EstadoDeDescarga.SIN_CONEXION)
                    else -> actual + (id to EstadoDeDescarga.ERROR)
                }
            }
        }
    }

    /** Borra la foto [id], ya confirmado por el alumno. Ignora un segundo toque mientras se borra. */
    fun onBorrar(id: String) {
        if (borrando.value) return
        borrando.value = true
        viewModelScope.launch {
            val resultado = repositorio.borrarFoto(id)
            borrando.value = false
            _eventos.send(
                when (resultado.exceptionOrNull()) {
                    null -> EventoDeFotos.FotoBorrada
                    is ErrorDeProgreso.SinConexion -> EventoDeFotos.SinConexionParaBorrar
                    else -> EventoDeFotos.NoSePudoBorrar
                },
            )
        }
    }
}
