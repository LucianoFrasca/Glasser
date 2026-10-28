package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.valoresIniciales
import com.glasser.android.navigation.ARGUMENTO_EJERCICIO_RUTINA_ID
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Registrar serie: carga peso, repeticiones y, si el ejercicio lo pide, RIR, y guarda la serie en Room y en
 * la cola de salida, sin red (spec §6). Los valores arrancan precargados con [valoresIniciales], que se
 * calculan una sola vez al abrir: lo que el alumno cambia después no se pisa. El peso nunca arranca en 0.
 *
 * Es el dueño del registro. Al guardar abre el descanso de la serie ([DescansoRepository.iniciar]) y avisa por
 * [serieGuardada] con el id de la serie y si hay cronómetro; la pantalla se cierra. Sin cronómetro la Sesión es
 * la dueña de "Deshacer" y se entera por su propio ViewModel; con cronómetro lo ofrece el Cronómetro (D-86).
 */
@HiltViewModel
class RegistrarSerieViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repositorio: EntrenamientoRepository,
    private val descansos: DescansoRepository,
) : ViewModel() {

    // Los argumentos de la ruta se leen por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))
    private val ejercicioRutinaId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_EJERCICIO_RUTINA_ID))

    private val _uiState = MutableStateFlow<RegistrarSerieUiState>(RegistrarSerieUiState.Cargando)
    val uiState: StateFlow<RegistrarSerieUiState> = _uiState.asStateFlow()

    private val _serieGuardada = Channel<SerieGuardada>(Channel.BUFFERED)

    /** La serie guardada, una sola vez por cada guardado exitoso. */
    val serieGuardada: Flow<SerieGuardada> = _serieGuardada.receiveAsFlow()

    init {
        viewModelScope.launch { cargar() }
    }

    fun onPesoChange(texto: String) = editar { copy(pesoTexto = texto.take(LARGO_MAXIMO_DEL_TEXTO)) }

    /** El stepper de peso: el valor llega ya dentro del rango, en centésimas de kg. */
    fun onPesoPaso(centesimasKg: Int) = editar { copy(pesoTexto = formatearPeso(centesimasKg)) }

    fun onRepeticionesChange(texto: String) = editar { copy(repeticionesTexto = texto.take(LARGO_MAXIMO_DEL_TEXTO)) }

    fun onRepeticionesPaso(repeticiones: Int) = editar { copy(repeticionesTexto = repeticiones.toString()) }

    /** Elegir el RIR que ya estaba elegido lo saca: no es obligatorio y no hay otra forma de volver a "sin elegir". */
    fun onRirChange(elegido: Int) = editar {
        copy(rir = elegido.takeIf { it != rir && it in LimitesEntrenamiento.RIR })
    }

    /** "Guardar serie". Ignora el toque si no se puede guardar o si ya se está guardando. */
    fun onGuardar() {
        val contenido = _uiState.value as? RegistrarSerieUiState.Contenido ?: return
        val serie = contenido.aNuevaSerie(ejercicioRutinaId)
        if (contenido.guardando || serie == null) return
        // Se marca antes de lanzar: un segundo toque en el mismo cuadro ya encuentra "guardando".
        _uiState.value = contenido.copy(guardando = true, errorAlGuardar = false)
        viewModelScope.launch {
            repositorio.registrarSerie(entrenamientoId, serie).fold(
                // Se queda en "guardando": la pantalla se cierra y no hay nada más que tocar.
                onSuccess = { serieId ->
                    // Si el descanso no se pudo abrir, la serie igual quedó guardada: se sigue sin cronómetro.
                    val descanso = descansos.iniciar(serieId).getOrNull()
                    _serieGuardada.send(SerieGuardada(serieId, conDescanso = descanso != null))
                },
                onFailure = { _uiState.update { estado -> estado.conErrorAlGuardar() } },
            )
        }
    }

    private suspend fun cargar() {
        val sesion = repositorio.observarSesion(entrenamientoId).first()
        val ejercicio = sesion?.takeIf { it.finalizadoEn == null }
            ?.ejercicios
            ?.firstOrNull { it.id == ejercicioRutinaId }
        // Un extra no tiene objetivo: esta pantalla lo registra desde la 10d (D-96).
        val objetivo = ejercicio?.objetivo
        if (ejercicio == null || objetivo == null) {
            _uiState.value = RegistrarSerieUiState.NoDisponible
            return
        }
        val seriesDelEjercicio = repositorio.observarSeries(entrenamientoId).first().filter(ejercicio::incluye)
        val ultimaVez = repositorio.observarUltimaVez(listOf(ejercicio.ejercicioId)).first()[ejercicio.ejercicioId]
        val valores = valoresIniciales(ejercicio, seriesDelEjercicio, ultimaVez)
        _uiState.value = RegistrarSerieUiState.Contenido(
            ejercicioNombre = ejercicio.nombre,
            numeroDeSerie = seriesDelEjercicio.size + 1,
            seriesPlanificadas = objetivo.series,
            repeticionesMin = objetivo.repeticionesMin,
            repeticionesMax = objetivo.repeticionesMax,
            ultimaVez = ultimaVez?.primera?.let { UltimaVezDeEjercicio(it.pesoCentesimasKg, it.repeticiones) },
            nota = ejercicio.nota,
            pideRir = ejercicio.pideRir,
            pesoTexto = valores.pesoCentesimasKg?.let(::formatearPeso).orEmpty(),
            repeticionesTexto = valores.repeticiones?.toString().orEmpty(),
            rir = valores.rir,
            enfocarPeso = valores.pesoCentesimasKg == null,
        )
    }

    /** Aplica [cambio] mientras no se esté guardando: lo que se toca con el guardado en marcha ya no cuenta. */
    private fun editar(cambio: RegistrarSerieUiState.Contenido.() -> RegistrarSerieUiState.Contenido) {
        _uiState.update { estado ->
            if (estado is RegistrarSerieUiState.Contenido && !estado.guardando) estado.cambio() else estado
        }
    }

    private fun RegistrarSerieUiState.conErrorAlGuardar(): RegistrarSerieUiState =
        if (this is RegistrarSerieUiState.Contenido) copy(guardando = false, errorAlGuardar = true) else this
}

/** La serie [serieId] quedó guardada; [conDescanso]: se abrió un descanso y hay que ir al Cronómetro. */
data class SerieGuardada(val serieId: String, val conDescanso: Boolean)
