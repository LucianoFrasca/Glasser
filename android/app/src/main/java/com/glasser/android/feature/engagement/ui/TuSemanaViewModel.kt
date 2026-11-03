package com.glasser.android.feature.engagement.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementAlumnoRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.ultimaSemanaCerrada
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Tu semana" (engagement.md 4.2 y 6.2). Lee el resumen de la semana vista siempre de Room
 * ([EngagementAlumnoRepository.observarResumen]); la red solo lo actualiza y nunca bloquea: con copia se ve al
 * instante y sin copia hay un esqueleto con tope de 10 s. Arranca en la última semana cerrada y se navega de a una
 * semana; el `204` del backend (no hay resumen) no es un error y detiene la navegación hacia atrás.
 */
@HiltViewModel
class TuSemanaViewModel @Inject constructor(
    private val engagement: EngagementAlumnoRepository,
    entrenamientos: EntrenamientoRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    private val ultimaCerrada: LocalDate = ultimaSemanaCerrada(reloj().atZone(ZoneId.systemDefault()).toLocalDate())
    private val semana = MutableStateFlow(ultimaCerrada)
    private val descarga = MutableStateFlow(Descarga(ultimaCerrada, Fase.EN_CURSO))
    private var trabajo: Job? = null

    private val sinEnviar = entrenamientos.observarEstadoDeEnvio()
        .map { it.registrosSinEnviar > 0 || it.hayOtrasOperacionesSinEnviar }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TuSemanaUiState> = semana.flatMapLatest { vista ->
        combine(engagement.observarResumen(vista), descarga, sinEnviar) { copia, intento, pendientes ->
            val fase = if (intento.semana == vista) intento.fase else Fase.EN_CURSO
            TuSemanaUiState(
                semana = vista,
                ultimaCerrada = ultimaCerrada,
                contenido = contenidoDe(copia, fase, vista),
                hayRegistrosSinEnviar = pendientes,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TuSemanaUiState(ultimaCerrada, ultimaCerrada))

    init {
        refrescar(ultimaCerrada)
    }

    /** "Semana anterior": ignora el toque si el estado lo deshabilita. */
    fun onSemanaAnterior() {
        if (uiState.value.puedeIrALaAnterior) irA(semana.value.minusWeeks(1))
    }

    /** "Semana siguiente" y "Volver a la semana siguiente". */
    fun onSemanaSiguiente() {
        if (uiState.value.puedeIrALaSiguiente) irA(semana.value.plusWeeks(1))
    }

    /** "Reintentar": vuelve a pedir la semana que se está viendo. */
    fun onReintentar() = refrescar(semana.value)

    private fun irA(destino: LocalDate) {
        semana.value = destino
        refrescar(destino)
    }

    private fun refrescar(lunes: LocalDate) {
        trabajo?.cancel()
        descarga.value = Descarga(lunes, Fase.EN_CURSO)
        trabajo = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { engagement.refrescarResumen(lunes) }
            val fase = resultado?.fold(
                onSuccess = { if (it is DescargaDeResumen.SinResumen) Fase.SIN_RESUMEN else Fase.EXITOSA },
                onFailure = { error ->
                    when (error) {
                        is ErrorDeEngagement.SinConexion -> Fase.SIN_CONEXION
                        is ErrorDeEngagement.SinConsentimiento -> Fase.SIN_CONSENTIMIENTO
                        else -> Fase.ERROR
                    }
                },
            ) ?: Fase.ERROR
            descarga.value = Descarga(lunes, fase)
        }
    }

    private fun contenidoDe(copia: ResumenSemanal?, fase: Fase, vista: LocalDate): ContenidoDeSemana =
        when {
            fase == Fase.SIN_CONSENTIMIENTO -> ContenidoDeSemana.SinConsentimiento
            copia != null -> ContenidoDeSemana.Resumen(
                resumen = copia,
                aviso = when (fase) {
                    Fase.SIN_CONEXION -> AvisoDeResumen.SinConexion
                    Fase.ERROR -> AvisoDeResumen.ConError
                    else -> AvisoDeResumen.Ninguno
                },
            )
            fase == Fase.SIN_RESUMEN ->
                if (vista < ultimaCerrada) ContenidoDeSemana.SinResumenDeEsaSemana else ContenidoDeSemana.SinResumenTodavia
            fase == Fase.SIN_CONEXION -> ContenidoDeSemana.SinConexion
            fase == Fase.ERROR -> ContenidoDeSemana.Error
            else -> ContenidoDeSemana.Cargando
        }

    private enum class Fase { EN_CURSO, EXITOSA, SIN_RESUMEN, SIN_CONEXION, SIN_CONSENTIMIENTO, ERROR }

    private data class Descarga(val semana: LocalDate, val fase: Fase)
}
