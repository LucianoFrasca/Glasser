package com.glasser.android.feature.engagement.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.engagement.domain.AlertasDeAlumno
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.Tablero
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Efectos de una sola vez de la pantalla de alertas: el snackbar y la háptica salen de acá. */
sealed interface AlertasEvento {

    /** La tarjeta quedó vista: snackbar "Alerta marcada como vista." y háptica de confirmación. */
    data object AlertaMarcada : AlertasEvento

    /** No se pudo marcar: háptica de rechazo (el mensaje queda dentro de la tarjeta). */
    data object NoSePudoMarcar : AlertasEvento
}

/**
 * Las alertas de un alumno del coach (engagement.md 4.4 y 6.4). Lee de Room ([EngagementCoachRepository.observarAlertas]); la
 * red solo la actualiza. "Marcar vista" es una llamada en línea sin actualización optimista: la tarjeta pasa a "Vistas"
 * cuando Room cambia con el dato del servidor. El alumno se fija con [iniciar] desde la navegación (las rutas no llevan ids).
 */
@HiltViewModel
class AlertasViewModel @Inject constructor(
    private val coach: EngagementCoachRepository,
) : ViewModel() {

    private val alumnoId = MutableStateFlow<String?>(null)
    private val fase = MutableStateFlow(Fase.EN_CURSO)
    private val marcado = MutableStateFlow(Marcado())
    private var trabajo: Job? = null

    private val _eventos = Channel<AlertasEvento>(Channel.BUFFERED)
    val eventos: Flow<AlertasEvento> = _eventos.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<AlertasUiState> = alumnoId.filterNotNull().flatMapLatest { id ->
        combine(coach.observarAlertas(id), coach.observarTablero(), fase, marcado) { copia, tablero, faseActual, marcas ->
            estadoDe(id, copia, tablero, faseActual, marcas)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AlertasUiState())

    /** Fija el alumno de la pantalla y baja sus alertas. Se ignora si ya está iniciado con ese alumno. */
    fun iniciar(id: String) {
        if (alumnoId.value == id) return
        alumnoId.value = id
        marcado.value = Marcado()
        refrescar(id)
    }

    /** "Reintentar": vuelve a pedir las alertas. */
    fun onReintentar() {
        val id = alumnoId.value ?: return
        trabajo?.cancel()
        refrescar(id)
    }

    /**
     * "Marcar vista" de la tarjeta [tarjetaId]. Se ignora sin red, si esa tarjeta ya se está marcando o si no está abierta.
     * Una tarjeta que junta dos alertas las marca a las dos.
     */
    fun onMarcarVista(tarjetaId: String) {
        val id = alumnoId.value ?: return
        val estado = uiState.value
        val lista = estado.pantalla as? PantallaDeAlertas.Lista ?: return
        val tarjeta = lista.abiertas.firstOrNull { it.id == tarjetaId } ?: return
        if (!estado.puedeMarcar || tarjetaId in estado.marcando) return

        marcado.update { it.copy(marcando = it.marcando + tarjetaId, errores = it.errores - tarjetaId) }
        viewModelScope.launch {
            var fallo: Throwable? = null
            for (alertaId in tarjeta.ids) {
                fallo = coach.marcarVista(id, alertaId).exceptionOrNull()
                if (fallo != null) break
            }
            marcado.update { it.copy(marcando = it.marcando - tarjetaId) }
            when {
                fallo == null -> _eventos.send(AlertasEvento.AlertaMarcada)
                fallo is ErrorDeEngagement.SinConexion -> fase.value = Fase.SIN_CONEXION
                else -> {
                    val error = if (fallo is ErrorDeEngagement.NoEncontrado) ErrorAlMarcar.YaNoDisponible else ErrorAlMarcar.NoSePudo
                    marcado.update { it.copy(errores = it.errores + (tarjetaId to error)) }
                    _eventos.send(AlertasEvento.NoSePudoMarcar)
                    // Un 404 puede ser que el alumno o la alerta ya no estén: se vuelve a bajar la lista (6.4).
                    if (fallo is ErrorDeEngagement.NoEncontrado) {
                        trabajo?.cancel()
                        refrescar(id)
                    }
                }
            }
        }
    }

    private fun refrescar(id: String) {
        fase.value = Fase.EN_CURSO
        trabajo = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { coach.refrescarAlertas(id) }
            fase.value = resultado?.fold(
                onSuccess = { Fase.EXITOSA },
                onFailure = { error ->
                    when (error) {
                        is ErrorDeEngagement.SinConexion -> Fase.SIN_CONEXION
                        is ErrorDeEngagement.NoEncontrado -> Fase.NO_ENCONTRADO
                        else -> Fase.ERROR
                    }
                },
            ) ?: Fase.ERROR
        }
    }

    private fun estadoDe(
        id: String,
        copia: AlertasDeAlumno?,
        tablero: Tablero?,
        fase: Fase,
        marcas: Marcado,
    ): AlertasUiState {
        val nombre = tablero?.alumnos?.firstOrNull { it.alumnoId == id }?.nombre
        val aviso = when (fase) {
            Fase.SIN_CONEXION -> AvisoDeAlertas.SinConexion
            Fase.ERROR -> AvisoDeAlertas.ConError
            else -> AvisoDeAlertas.Ninguno
        }
        val pantalla = when {
            fase == Fase.NO_ENCONTRADO -> PantallaDeAlertas.NoEncontrado
            copia != null -> {
                val tarjetas = agruparAlertas(copia.alertas)
                PantallaDeAlertas.Lista(
                    abiertas = tarjetas.filter { it.estado == EstadoDeAlerta.ABIERTA },
                    vistas = tarjetas.filter { it.estado == EstadoDeAlerta.VISTA },
                )
            }
            fase == Fase.SIN_CONEXION -> PantallaDeAlertas.SinConexion
            fase == Fase.ERROR -> PantallaDeAlertas.Error
            else -> PantallaDeAlertas.Cargando
        }
        return AlertasUiState(
            nombre = nombre,
            pantalla = pantalla,
            aviso = if (copia != null) aviso else AvisoDeAlertas.Ninguno,
            marcando = marcas.marcando,
            errores = marcas.errores,
        )
    }

    private enum class Fase { EN_CURSO, EXITOSA, SIN_CONEXION, NO_ENCONTRADO, ERROR }

    private data class Marcado(
        val marcando: Set<String> = emptySet(),
        val errores: Map<String, ErrorAlMarcar> = emptyMap(),
    )
}
