package com.glasser.android.feature.engagement.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.SesionRepository
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.Tablero
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import java.time.Duration
import java.time.Instant
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El tablero del coach (engagement.md 4.3 y 6.3). Lee siempre de Room ([EngagementCoachRepository.observarTablero]):
 * con copia la lista se ve al instante y sin copia hay un esqueleto con tope de 10 s. La red solo actualiza Room. Leer el
 * tablero es lo que genera las alertas en el backend (D-159), así que la pantalla lo refresca cada vez que se abre
 * ([onAbierto]). También ofrece el cierre de sesión con confirmación: reutiliza [SesionRepository.logout], igual que Hoy del
 * alumno, y la navegación vuelve sola a Login cuando la sesión se borra.
 */
@HiltViewModel
class TableroViewModel @Inject constructor(
    private val coach: EngagementCoachRepository,
    private val sesionRepository: SesionRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    /** Cómo terminó el último pedido; se conserva mientras se vuelve a pedir, para que el aviso o el error no parpadeen. */
    private val fase = MutableStateFlow(Fase.SIN_RESULTADO)
    private val actualizando = MutableStateFlow(true)
    private val cierre = MutableStateFlow(Cierre.NO_PEDIDO)
    private var ultimoIntento: Instant? = null
    private var trabajo: Job? = null

    val uiState: StateFlow<TableroUiState> = combine(coach.observarTablero(), fase, actualizando, cierre) { copia, faseActual, enCurso, cierreActual ->
        estadoDe(copia, faseActual, enCurso).copy(
            confirmandoCierre = cierreActual == Cierre.PREGUNTANDO,
            cerrandoSesion = cierreActual == Cierre.CERRANDO,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TableroUiState())

    /**
     * La pantalla se abrió o volvió a primer plano: baja el tablero, salvo que ya haya un pedido en curso o que el último
     * haya terminado hace menos de 60 s (el backend genera alertas al leerlo, D-159). Con [forzar] (la vuelta desde
     * Alertas, donde pudo cambiar algo) no hay antirrebote.
     */
    fun onAbierto(forzar: Boolean = false) {
        if (trabajo?.isActive == true) return
        val ultimo = ultimoIntento
        if (!forzar && ultimo != null && Duration.between(ultimo, reloj()) < ANTIRREBOTE) return
        refrescar()
    }

    /** "Reintentar": vuelve a pedir el tablero. */
    fun onReintentar() {
        trabajo?.cancel()
        refrescar()
    }

    /** Abre el diálogo de confirmación: volver a entrar necesita red, así que siempre se pregunta. */
    fun onCerrarSesion() {
        cierre.update { if (it == Cierre.NO_PEDIDO) Cierre.PREGUNTANDO else it }
    }

    fun onCancelarCierreDeSesion() {
        cierre.update { if (it == Cierre.PREGUNTANDO) Cierre.NO_PEDIDO else it }
    }

    fun onConfirmarCierreDeSesion() {
        if (cierre.value != Cierre.PREGUNTANDO) return
        cierre.value = Cierre.CERRANDO
        viewModelScope.launch {
            try {
                sesionRepository.logout()
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                // Si falla, el botón vuelve a estar disponible para reintentar.
                cierre.value = Cierre.NO_PEDIDO
            }
        }
    }

    private fun refrescar() {
        actualizando.value = true
        trabajo = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { coach.refrescarTablero() }
            fase.value = resultado?.fold(
                onSuccess = { Fase.EXITOSA },
                onFailure = { if (it is ErrorDeEngagement.SinConexion) Fase.SIN_CONEXION else Fase.ERROR },
            ) ?: Fase.ERROR
            ultimoIntento = reloj()
            actualizando.value = false
        }
    }

    private fun estadoDe(copia: Tablero?, fase: Fase, actualizando: Boolean): TableroUiState {
        val aviso = when (fase) {
            Fase.SIN_CONEXION -> AvisoDeTablero.SinConexion
            Fase.ERROR -> AvisoDeTablero.ConError
            else -> AvisoDeTablero.Ninguno
        }
        if (copia == null) {
            val contenido = when (fase) {
                Fase.SIN_CONEXION -> ContenidoDeTablero.SinConexion
                Fase.ERROR -> ContenidoDeTablero.Error
                else -> ContenidoDeTablero.Cargando
            }
            return TableroUiState(contenido = contenido, actualizando = actualizando)
        }
        val contenido = if (copia.alumnos.isEmpty()) {
            ContenidoDeTablero.Vacio
        } else {
            val (paraMirar, alDia) = copia.alumnos.partition(AlumnoEnTablero::requiereMirada)
            ContenidoDeTablero.Alumnos(paraMirar = paraMirar, alDia = alDia)
        }
        return TableroUiState(
            contenido = contenido,
            aviso = aviso,
            actualizadoEn = copia.actualizadoEn,
            actualizando = actualizando,
        )
    }

    private enum class Fase { SIN_RESULTADO, EXITOSA, SIN_CONEXION, ERROR }

    private enum class Cierre { NO_PEDIDO, PREGUNTANDO, CERRANDO }

    private companion object {
        val ANTIRREBOTE: Duration = Duration.ofSeconds(60)
    }
}

/** Un alumno va en "Para mirar" si está inactivo o tiene alguna alerta abierta (engagement.md 6.3). */
internal fun AlumnoEnTablero.requiereMirada(): Boolean = inactivo || alertasAbiertas.isNotEmpty()
