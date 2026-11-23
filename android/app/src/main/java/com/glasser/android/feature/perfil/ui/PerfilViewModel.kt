package com.glasser.android.feature.perfil.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.AvisoDeCuentaEliminada
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.auth.domain.SesionRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.perfil.domain.ErrorDePerfil
import com.glasser.android.feature.perfil.domain.PerfilRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel de Perfil: cerrar sesión, exportar los datos y eliminar la cuenta (RNF-29). Exportar y eliminar son
 * operaciones en línea, fuera de la cola de salida: se chequea la red al tocar y, sin ella, no se hace el pedido.
 * Cada una admite un solo intento a la vez.
 *
 * Eliminar solo borra lo local cuando el backend lo confirma, y eso lo hace el repositorio: al terminar bien la
 * sesión cambia y la navegación vuelve a Login sola; este ViewModel solo deja el aviso para Login
 * ([AvisoDeCuentaEliminada]). Cerrar sesión no se bloquea y conserva los registros sin enviar (D-57). La
 * conectividad se consulta al abrir cada diálogo, no al crear el ViewModel (D-64).
 */
@HiltViewModel
class PerfilViewModel @Inject constructor(
    private val perfilRepository: PerfilRepository,
    entrenamientoRepository: EntrenamientoRepository,
    private val sesionRepository: SesionRepository,
    private val conectividad: Conectividad,
    private val avisoDeCuentaEliminada: AvisoDeCuentaEliminada,
) : ViewModel() {

    private val exportacion = MutableStateFlow<EstadoDeExportacion>(EstadoDeExportacion.Reposo)
    private val cierre = MutableStateFlow<EstadoDeCierre>(EstadoDeCierre.NoPedido)
    private val eliminacion = MutableStateFlow<EstadoDeEliminacion>(EstadoDeEliminacion.Cerrada)

    private val _eventos = Channel<EventoDePerfil>(Channel.BUFFERED)

    /** Una sola vez cada uno: compartir la exportación y el aviso de que no se pudo cerrar la sesión. */
    val eventos: Flow<EventoDePerfil> = _eventos.receiveAsFlow()

    private val lecturaLocal = combine(
        sesionRepository.sesionActual(),
        entrenamientoRepository.observarEstadoDeEnvio(),
        entrenamientoRepository.observarEnCurso().map { it != null },
    ) { sesion, envio, enCurso -> PerfilUiState(sesion?.nombre, sesion?.email, envio = envio, hayEntrenamientoEnCurso = enCurso) }

    val uiState: StateFlow<PerfilUiState> = combine(
        lecturaLocal,
        exportacion,
        cierre,
        eliminacion,
    ) { local, exportando, cerrando, eliminando ->
        local.copy(exportacion = exportando, cierre = cerrando, eliminacion = eliminando)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PerfilUiState())

    /** Se lee de los flujos de origen y no de [uiState], que puede tardar un cuadro en reflejar el último cambio. */
    private val ocupado: Boolean
        get() = exportacion.value == EstadoDeExportacion.Preparando || cierre.value == EstadoDeCierre.Cerrando

    /** "Exportar mis datos". Sin conexión no se hace el pedido; con uno en curso, se ignora el toque. */
    fun onExportar() {
        if (ocupado) return
        if (!conectividad.hayConexion()) {
            exportacion.value = EstadoDeExportacion.SinConexion
            return
        }
        exportacion.value = EstadoDeExportacion.Preparando
        viewModelScope.launch {
            perfilRepository.exportarDatos().fold(
                onSuccess = { archivo ->
                    exportacion.value = EstadoDeExportacion.Reposo
                    _eventos.send(EventoDePerfil.CompartirExportacion(archivo))
                },
                onFailure = { error ->
                    exportacion.value = if (error is ErrorDePerfil.SinConexion) {
                        EstadoDeExportacion.SinConexion
                    } else {
                        EstadoDeExportacion.ConError
                    }
                },
            )
        }
    }

    /** El sistema no tiene con qué compartir el archivo: se muestra el error genérico de exportar. */
    fun onNoSePudoCompartir() {
        exportacion.value = EstadoDeExportacion.ConError
    }

    /** Abre el diálogo de eliminar; ahí mismo se consulta si hay conexión. */
    fun onEliminarCuenta() {
        if (ocupado || eliminacion.value != EstadoDeEliminacion.Cerrada) return
        eliminacion.value = EstadoDeEliminacion.Abierta(sinConexion = !conectividad.hayConexion())
    }

    fun onCancelarEliminacion() {
        eliminacion.update { if (it is EstadoDeEliminacion.Abierta && !it.eliminando) EstadoDeEliminacion.Cerrada else it }
    }

    /**
     * Pide eliminar la cuenta. Sin red o con un fallo, no se borra nada y el diálogo sigue abierto con el motivo; con
     * éxito el repositorio ya borró lo local y cerró la sesión, así que solo queda el aviso para Login.
     */
    fun onConfirmarEliminacion() {
        val abierta = eliminacion.value as? EstadoDeEliminacion.Abierta ?: return
        if (abierta.eliminando) return
        eliminacion.value = abierta.copy(eliminando = true, error = null)
        viewModelScope.launch {
            val resultado = if (conectividad.hayConexion()) {
                perfilRepository.eliminarCuenta()
            } else {
                Result.failure(ErrorDePerfil.SinConexion())
            }
            resultado.fold(
                onSuccess = {
                    avisoDeCuentaEliminada.avisar()
                    eliminacion.value = EstadoDeEliminacion.Cerrada
                },
                onFailure = { error ->
                    eliminacion.value = abierta.copy(
                        eliminando = false,
                        error = if (error is ErrorDePerfil.SinConexion) ErrorAlEliminar.SinConexion else ErrorAlEliminar.Otro,
                    )
                },
            )
        }
    }

    /** Abre el diálogo de confirmación; ahí mismo se consulta si hay conexión (D-64). */
    fun onCerrarSesion() {
        if (ocupado || cierre.value != EstadoDeCierre.NoPedido) return
        cierre.value = EstadoDeCierre.Preguntando(sinConexion = !conectividad.hayConexion())
    }

    fun onCancelarCierreDeSesion() {
        cierre.update { if (it is EstadoDeCierre.Preguntando) EstadoDeCierre.NoPedido else it }
    }

    fun onConfirmarCierreDeSesion() {
        if (cierre.value !is EstadoDeCierre.Preguntando) return
        cierre.value = EstadoDeCierre.Cerrando
        viewModelScope.launch {
            try {
                sesionRepository.logout()
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                // Si el logout falla, las filas tienen que volver a estar disponibles y el alumno tiene que enterarse.
                cierre.value = EstadoDeCierre.NoPedido
                _eventos.send(EventoDePerfil.ErrorAlCerrarSesion)
            }
        }
    }
}
