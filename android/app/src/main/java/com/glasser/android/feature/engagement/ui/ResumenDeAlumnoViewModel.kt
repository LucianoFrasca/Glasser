package com.glasser.android.feature.engagement.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.ultimaSemanaCerrada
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Estado del resumen semanal de un alumno visto por el coach: la misma pantalla que "Tu semana" ([semana]) con el
 * [nombre] del alumno, que sale del tablero cacheado (`null` si no está).
 */
data class ResumenDeAlumnoUiState(
    val semana: TuSemanaUiState,
    val nombre: String? = null,
)

/**
 * Resumen semanal de un alumno del coach (engagement.md 4.2 y 6.2). Igual que [TuSemanaViewModel]: lee de Room
 * ([EngagementCoachRepository.observarResumen]), la red solo actualiza y nunca bloquea, y el `204` no es un error. Dos
 * diferencias del coach: sin la línea de registros sin enviar, y el caso "alumno no disponible" (`404`, o un resumen que
 * Room no muestra porque el alumno ya no está en el tablero, D-171). El alumno se fija con [iniciar].
 */
@HiltViewModel
class ResumenDeAlumnoViewModel @Inject constructor(
    private val coach: EngagementCoachRepository,
    reloj: () -> Instant,
) : ViewModel() {

    private val ultimaCerrada: LocalDate = ultimaSemanaCerrada(reloj().atZone(ZoneId.systemDefault()).toLocalDate())
    private val alumnoId = MutableStateFlow<String?>(null)
    private val semana = MutableStateFlow(ultimaCerrada)
    private val descarga = MutableStateFlow(Descarga(ultimaCerrada, Fase.EN_CURSO))
    private var trabajo: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ResumenDeAlumnoUiState> = alumnoId.filterNotNull().flatMapLatest { id ->
        semana.flatMapLatest { vista ->
            combine(coach.observarResumen(id, vista), coach.observarTablero(), descarga) { copia, tablero, intento ->
                val fase = if (intento.semana == vista) intento.fase else Fase.EN_CURSO
                val enElTablero = tablero?.alumnos?.firstOrNull { it.alumnoId == id }
                ResumenDeAlumnoUiState(
                    semana = TuSemanaUiState(
                        semana = vista,
                        ultimaCerrada = ultimaCerrada,
                        contenido = contenidoDe(copia, fase, vista),
                    ),
                    nombre = enElTablero?.nombre,
                )
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ResumenDeAlumnoUiState(TuSemanaUiState(ultimaCerrada, ultimaCerrada)),
    )

    /** El estado cuando no hay alumno seleccionado (por ejemplo tras la muerte del proceso): no hay nada que cargar. */
    val sinAlumno = ResumenDeAlumnoUiState(
        TuSemanaUiState(ultimaCerrada, ultimaCerrada, ContenidoDeSemana.NoDisponible),
    )

    /** Fija el alumno y baja la última semana cerrada. Se ignora si ya está iniciado con ese alumno. */
    fun iniciar(id: String) {
        if (alumnoId.value == id) return
        alumnoId.value = id
        refrescar(id, ultimaCerrada)
    }

    /** "Semana anterior": ignora el toque si el estado lo deshabilita. */
    fun onSemanaAnterior() {
        if (uiState.value.semana.puedeIrALaAnterior) irA(semana.value.minusWeeks(1))
    }

    /** "Semana siguiente" y "Volver a la semana siguiente". */
    fun onSemanaSiguiente() {
        if (uiState.value.semana.puedeIrALaSiguiente) irA(semana.value.plusWeeks(1))
    }

    /** "Reintentar": vuelve a pedir la semana que se está viendo. */
    fun onReintentar() {
        val id = alumnoId.value ?: return
        refrescar(id, semana.value)
    }

    private fun irA(destino: LocalDate) {
        val id = alumnoId.value ?: return
        semana.value = destino
        refrescar(id, destino)
    }

    private fun refrescar(id: String, lunes: LocalDate) {
        trabajo?.cancel()
        descarga.value = Descarga(lunes, Fase.EN_CURSO)
        trabajo = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { coach.refrescarResumen(id, lunes) }
            val fase = resultado?.fold(
                onSuccess = { if (it is DescargaDeResumen.SinResumen) Fase.SIN_RESUMEN else Fase.EXITOSA },
                onFailure = { error ->
                    when (error) {
                        is ErrorDeEngagement.SinConexion -> Fase.SIN_CONEXION
                        is ErrorDeEngagement.SinConsentimiento -> Fase.SIN_CONSENTIMIENTO
                        is ErrorDeEngagement.NoEncontrado -> Fase.NO_DISPONIBLE
                        else -> Fase.ERROR
                    }
                },
            ) ?: Fase.ERROR
            descarga.value = Descarga(lunes, fase)
        }
    }

    private fun contenidoDe(
        copia: ResumenSemanal?,
        fase: Fase,
        vista: LocalDate,
    ): ContenidoDeSemana = when {
        fase == Fase.NO_DISPONIBLE -> ContenidoDeSemana.NoDisponible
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
        // Bajó bien pero Room no lo muestra: el alumno no está en el tablero cacheado, o no hay tablero (D-171).
        fase == Fase.EXITOSA -> ContenidoDeSemana.NoDisponible
        fase == Fase.SIN_CONEXION -> ContenidoDeSemana.SinConexion
        fase == Fase.ERROR -> ContenidoDeSemana.Error
        else -> ContenidoDeSemana.Cargando
    }

    private enum class Fase { EN_CURSO, EXITOSA, SIN_RESUMEN, SIN_CONEXION, SIN_CONSENTIMIENTO, NO_DISPONIBLE, ERROR }

    private data class Descarga(val semana: LocalDate, val fase: Fase)
}
