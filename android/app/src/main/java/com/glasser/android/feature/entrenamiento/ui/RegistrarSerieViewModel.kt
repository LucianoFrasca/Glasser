package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.entrenamiento.domain.DESCANSO_DE_UN_EXTRA
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.EjercicioEnSesion
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.valoresIniciales
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.navigation.ARGUMENTO_EJERCICIO_ID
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
 * Se abre de dos formas (spec §13): con el id de un ejercicio de la sesión (planificado, reemplazo o extra que ya
 * tiene series) o con el id del catálogo de un extra nuevo. El extra nuevo no existe en la sesión hasta que se
 * guarda su primera serie: salir sin guardar no deja nada, y al guardar se crea junto con la serie en una sola
 * escritura ([EntrenamientoRepository.registrarSerieDeExtraNuevo], D-100), así que si falla tampoco queda nada.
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
    private val catalogo: EjercicioRepository,
) : ViewModel() {

    // Los argumentos de la ruta se leen por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))
    private val ejercicioDeLaSesionId: String? = savedStateHandle.get<String>(ARGUMENTO_EJERCICIO_RUTINA_ID)
    private val ejercicioNuevoId: String? = savedStateHandle.get<String>(ARGUMENTO_EJERCICIO_ID)

    /** El id en la sesión del ejercicio al que se guarda; `null` en un extra nuevo, que se crea con la serie. */
    private var destinoId: String? = ejercicioDeLaSesionId

    private val _uiState = MutableStateFlow<RegistrarSerieUiState>(RegistrarSerieUiState.Cargando)
    val uiState: StateFlow<RegistrarSerieUiState> = _uiState.asStateFlow()

    private val _serieGuardada = Channel<SerieGuardada>(Channel.BUFFERED)

    /** La serie guardada, una sola vez por cada guardado exitoso. */
    val serieGuardada: Flow<SerieGuardada> = _serieGuardada.receiveAsFlow()

    init {
        require(ejercicioDeLaSesionId != null || ejercicioNuevoId != null) {
            "Registrar serie necesita un ejercicio de la sesión o un ejercicio del catálogo"
        }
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
        if (!contenido.puedeGuardar) return
        // Se marca antes de lanzar: un segundo toque en el mismo cuadro ya encuentra "guardando".
        _uiState.value = contenido.copy(guardando = true, errorAlGuardar = false)
        viewModelScope.launch {
            val destino = destinoId
            // Un extra nuevo todavía no tiene id en la sesión: la serie se arma solo con lo cargado.
            val serie = contenido.aNuevaSerie(destino.orEmpty())
            val resultado = when {
                serie == null -> null
                destino != null -> repositorio.registrarSerie(entrenamientoId, serie)
                else -> repositorio.registrarSerieDeExtraNuevo(
                    entrenamientoId = entrenamientoId,
                    ejercicioId = checkNotNull(ejercicioNuevoId),
                    pesoCentesimasKg = serie.pesoCentesimasKg,
                    repeticiones = serie.repeticiones,
                    rir = serie.rir,
                )
            }
            if (resultado == null) {
                _uiState.update { estado -> estado.conErrorAlGuardar() }
                return@launch
            }
            resultado.fold(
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
        val sesion = repositorio.observarSesion(entrenamientoId).first()?.takeIf { it.finalizadoEn == null }
        val ejercicio = sesion?.let { ejercicioAbierto(it) }
        if (ejercicio == null) {
            _uiState.value = RegistrarSerieUiState.NoDisponible
            return
        }
        // Si el ejercicio del catálogo ya es un extra de la sesión, la serie va a ese extra.
        if (destinoId == null && ejercicio.id.isNotEmpty()) destinoId = ejercicio.id
        val seriesDelEjercicio = repositorio.observarSeries(entrenamientoId).first().filter(ejercicio::incluye)
        val ultimaVez = repositorio.observarUltimaVez(listOf(ejercicio.ejercicioId)).first()[ejercicio.ejercicioId]
        val valores = valoresIniciales(ejercicio, seriesDelEjercicio, ultimaVez)
        _uiState.value = RegistrarSerieUiState.Contenido(
            ejercicioNombre = ejercicio.nombre,
            origen = ejercicio.origen,
            reemplazaA = ejercicio.reemplazaA,
            numeroDeSerie = seriesDelEjercicio.size + 1,
            objetivo = ejercicio.objetivo,
            ultimaVez = ultimaVez?.primera?.let { UltimaVezDeEjercicio(it.pesoCentesimasKg, it.repeticiones) },
            nota = ejercicio.nota,
            pideRir = ejercicio.pideRir,
            pesoTexto = valores.pesoCentesimasKg?.let(::formatearPeso).orEmpty(),
            repeticionesTexto = valores.repeticiones?.toString().orEmpty(),
            rir = valores.rir,
            enfocarPeso = valores.pesoCentesimasKg == null,
        )
    }

    /**
     * El ejercicio que se abre: el de la sesión con ese id o, en un extra nuevo, el extra de la sesión con ese
     * ejercicio del catálogo si ya existe, o uno armado con los datos del catálogo (con id vacío: todavía no existe
     * en la sesión). `null` si no es de la sesión, si el ejercicio del catálogo ya es un planificado o un reemplazo,
     * o si no está en el catálogo.
     */
    private suspend fun ejercicioAbierto(sesion: SesionDeEntrenamiento): EjercicioEnSesion? {
        if (ejercicioDeLaSesionId != null) return sesion.ejercicios.firstOrNull { it.id == ejercicioDeLaSesionId }
        val delCatalogoId = ejercicioNuevoId ?: return null
        val yaEnLaSesion = sesion.ejercicios.firstOrNull { it.ejercicioId == delCatalogoId }
        if (yaEnLaSesion != null) return yaEnLaSesion.takeIf { it.origen == OrigenDeEjercicio.EXTRA }
        val ejercicio = catalogo.ejercicio(delCatalogoId) ?: return null
        return EjercicioEnSesion(
            id = "",
            origen = OrigenDeEjercicio.EXTRA,
            ejercicioId = ejercicio.id,
            nombre = ejercicio.nombre,
            grupoMuscular = ejercicio.grupoMuscular.nombre,
            ejercicioRutinaId = null,
            reemplazaA = null,
            objetivo = null,
            descansoSegundos = DESCANSO_DE_UN_EXTRA,
            cargaSugeridaKg = null,
            pideRir = false,
            nota = null,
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
