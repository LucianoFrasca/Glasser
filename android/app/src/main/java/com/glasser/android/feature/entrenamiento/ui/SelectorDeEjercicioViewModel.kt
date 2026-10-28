package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.entrenamiento.domain.EjercicioEnSesion
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Selector de ejercicios del alumno (spec §13.2): elegir un ejercicio del catálogo para cambiar uno planificado
 * sin series o para sumar un extra. La lista sale siempre de la copia local del catálogo (regla 1), así que abre al
 * instante y funciona sin red; solo si el catálogo nunca bajó intenta descargarlo, con un tope de
 * [TOPE_ESPERA_MILISEGUNDOS] (D-97 lo baja en segundo plano al abrir Hoy).
 *
 * Está atado a la entrada de Sesión del grafo, como [SesionViewModel]: el texto y el grupo que se dejan al
 * sumar un extra se recuerdan mientras dure la visita a la sesión, y cada [abrir] para cambiar parte de nuevo desde
 * el grupo del ejercicio original. Elegir un ejercicio para cambiar escribe el reemplazo en Room y avisa por
 * [eventos]; para sumar solo avisa cuál se eligió, porque el extra se crea al guardar su primera serie.
 */
@HiltViewModel
class SelectorDeEjercicioViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val entrenamientos: EntrenamientoRepository,
    private val catalogo: EjercicioRepository,
    private val conectividad: Conectividad,
) : ViewModel() {

    // Se lee el argumento de la ruta por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))

    /**
     * Lo que se filtra. Con [grupoDelOriginal] el grupo es el del ejercicio que se cambia, que se resuelve contra el
     * catálogo (spec 13.2); elegir cualquier chip, "Todos" incluido, lo reemplaza.
     */
    private data class Filtro(val texto: String = "", val grupoId: String? = null, val grupoDelOriginal: Boolean = false)

    private data class Sincronizacion(
        val enCurso: Boolean = false,
        val intentada: Boolean = false,
        val error: ErrorDeCatalogo? = null,
    )

    private val modo = MutableStateFlow<ModoDelSelector?>(null)
    private val filtroAlAgregar = MutableStateFlow(Filtro())
    private val filtroAlCambiar = MutableStateFlow(Filtro(grupoDelOriginal = true))
    private val sincronizacion = MutableStateFlow(Sincronizacion())
    private var trabajoDeSincronizacion: Job? = null
    private val eligiendo = AtomicBoolean(false)

    private val _eventos = Channel<EventoDelSelector>(Channel.BUFFERED)

    /** Avisos de una sola vez: el cambio hecho, el extra elegido y sus fallas. */
    val eventos: Flow<EventoDelSelector> = _eventos.receiveAsFlow()

    private val sesion = entrenamientos.observarSesion(entrenamientoId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filtro: Flow<Filtro> = modo.flatMapLatest { actual ->
        when (actual) {
            ModoDelSelector.Agregar -> filtroAlAgregar
            is ModoDelSelector.Cambiar -> filtroAlCambiar
            null -> flowOf(Filtro())
        }
    }

    /** El ejercicio que se cambia, como está en la sesión ahora. */
    private val ejercicioACambiar: Flow<EjercicioEnSesion?> = combine(modo, sesion) { actual, sesionActual ->
        (actual as? ModoDelSelector.Cambiar)?.let { cambio ->
            sesionActual?.ejercicios?.firstOrNull { it.id == cambio.ejercicioRutinaId }
        }
    }.distinctUntilChanged()

    private val grupoEfectivo: Flow<String?> = combine(
        filtro,
        catalogo.gruposMusculares(),
        ejercicioACambiar,
    ) { filtroActual, grupos, aCambiar ->
        if (filtroActual.grupoDelOriginal) {
            grupos.firstOrNull { it.nombre == aCambiar?.grupoMuscular }?.id
        } else {
            filtroActual.grupoId
        }
    }.distinctUntilChanged()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val ejercicios: Flow<List<Ejercicio>?> = combine(
        // Vaciar el campo busca al instante; tipear espera a que el alumno deje de escribir.
        filtro.map { it.texto }.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILISEGUNDOS }.distinctUntilChanged(),
        grupoEfectivo,
    ) { texto, grupoId -> texto to grupoId }
        .flatMapLatest { (texto, grupoId) -> catalogo.buscar(texto, grupoId) }
        .map<List<Ejercicio>, List<Ejercicio>?> { it }
        .onStart { emit(null) }

    private val hayCopiaLocal: Flow<Boolean?> = catalogo.buscar("", null)
        .map<List<Ejercicio>, Boolean?> { it.isNotEmpty() }
        .distinctUntilChanged()
        .onStart { emit(null) }

    /**
     * Los ejercicios del catálogo que ya están en la sesión, en cualquier modo. Un extra sin series no existe en la
     * base (se borra al deshacer su única serie, spec 13.0), así que lo que la sesión devuelve ya cuenta.
     */
    private val idsEnLaSesion: Flow<Set<String>> = sesion
        .map { sesionActual -> sesionActual?.ejercicios.orEmpty().map { it.ejercicioId }.toSet() }
        .distinctUntilChanged()

    private data class Lectura(
        val modo: ModoDelSelector?,
        val ejercicioACambiar: String?,
        val filtro: Filtro,
        val grupoEfectivo: String?,
        val idsEnLaSesion: Set<String>,
    )

    val uiState: StateFlow<SelectorDeEjercicioUiState> = combine(
        combine(modo, ejercicioACambiar, filtro, grupoEfectivo, idsEnLaSesion) { m, aCambiar, f, g, ids ->
            Lectura(m, aCambiar?.nombre, f, g, ids)
        },
        catalogo.gruposMusculares(),
        ejercicios,
        hayCopiaLocal,
        sincronizacion,
    ) { lectura, grupos, lista, hayCopia, sync ->
        SelectorDeEjercicioUiState(
            modo = lectura.modo,
            ejercicioACambiar = lectura.ejercicioACambiar,
            texto = lectura.filtro.texto,
            grupoSeleccionadoId = lectura.grupoEfectivo,
            grupos = grupos,
            ejercicios = lista,
            hayCopiaLocal = hayCopia,
            idsEnLaSesion = lectura.idsEnLaSesion,
            sincronizando = sync.enCurso,
            sincronizoAlgunaVez = sync.intentada,
            errorSincro = sync.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILISEGUNDOS), SelectorDeEjercicioUiState())

    /**
     * Se abrió el selector en [nuevo]. Para cambiar, el filtro parte del grupo del ejercicio original; para sumar,
     * sigue como se dejó. Si el catálogo nunca bajó, intenta descargarlo.
     */
    fun abrir(nuevo: ModoDelSelector) {
        if (nuevo is ModoDelSelector.Cambiar) filtroAlCambiar.value = Filtro(grupoDelOriginal = true)
        eligiendo.set(false)
        modo.value = nuevo
        viewModelScope.launch {
            if (catalogo.buscar("", null).first().isEmpty()) sincronizar()
        }
    }

    fun onTextoChange(nuevo: String) = editarFiltro { it.copy(texto = nuevo.take(MAXIMO_CARACTERES_BUSQUEDA)) }

    /** Elige un grupo; tocar el que ya está elegido, o "Todos" (`null`), lo deselecciona. */
    fun onGrupoChange(id: String?) {
        val elegidoAhora = uiState.value.grupoSeleccionadoId
        editarFiltro { it.copy(grupoId = id.takeIf { nuevo -> nuevo != elegidoAhora }, grupoDelOriginal = false) }
    }

    fun limpiarFiltros() = editarFiltro { Filtro() }

    /**
     * Se tocó [ejercicio]. Un ejercicio que ya está en la sesión no se puede elegir. Al cambiar, escribe el reemplazo
     * y avisa con [EventoDelSelector.Cambiado]; al sumar, avisa con [EventoDelSelector.ElegidoParaAgregar] y no
     * escribe nada. Un segundo toque mientras se escribe no hace nada.
     */
    fun onEjercicioElegido(ejercicio: Ejercicio) {
        val estado = uiState.value
        if (ejercicio.id in estado.idsEnLaSesion || !eligiendo.compareAndSet(false, true)) return
        when (val actual = modo.value) {
            null -> eligiendo.set(false)
            ModoDelSelector.Agregar -> viewModelScope.launch {
                _eventos.send(EventoDelSelector.ElegidoParaAgregar(ejercicio.id))
                eligiendo.set(false)
            }
            is ModoDelSelector.Cambiar -> {
                val nombreAnterior = estado.ejercicioACambiar
                if (nombreAnterior == null) {
                    eligiendo.set(false)
                    return
                }
                viewModelScope.launch {
                    entrenamientos.reemplazarEjercicio(entrenamientoId, actual.ejercicioRutinaId, ejercicio.id).fold(
                        // Queda "eligiendo": la pantalla se va y no hay nada más que tocar.
                        onSuccess = {
                            _eventos.send(
                                EventoDelSelector.Cambiado(actual.ejercicioRutinaId, nombreAnterior, ejercicio.nombre),
                            )
                        },
                        onFailure = {
                            eligiendo.set(false)
                            _eventos.send(EventoDelSelector.NoSePudoCambiar)
                        },
                    )
                }
            }
        }
    }

    /**
     * "Reintentar" cuando el catálogo nunca bajó. Sin conexión responde al instante con un aviso; con conexión
     * vuelve a descargar, con el tope de [TOPE_ESPERA_MILISEGUNDOS].
     */
    fun onReintentar() {
        if (!conectividad.hayConexion()) {
            viewModelScope.launch { _eventos.send(EventoDelSelector.SinConexion) }
            return
        }
        sincronizar()
    }

    private fun editarFiltro(cambio: (Filtro) -> Filtro) {
        when (modo.value) {
            ModoDelSelector.Agregar -> filtroAlAgregar.update(cambio)
            is ModoDelSelector.Cambiar -> filtroAlCambiar.update(cambio)
            null -> Unit
        }
    }

    /** Trae el catálogo del backend. Nunca deja la pantalla esperando: pasado el tope se toma como falta de conexión. */
    private fun sincronizar() {
        if (trabajoDeSincronizacion?.isActive == true) return
        // Mientras reintenta, el último error sigue a la vista: el mensaje no desaparece para volver a un spinner.
        sincronizacion.update { it.copy(enCurso = true) }
        trabajoDeSincronizacion = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_ESPERA_MILISEGUNDOS) { catalogo.sincronizar() }
                ?: Result.failure(ErrorDeCatalogo.SinConexion())
            sincronizacion.value = Sincronizacion(
                enCurso = false,
                intentada = true,
                error = resultado.exceptionOrNull()?.let { it as? ErrorDeCatalogo ?: ErrorDeCatalogo.Inesperado() },
            )
        }
    }

    private companion object {
        const val DEBOUNCE_MILISEGUNDOS = 300L
        const val TOPE_ESPERA_MILISEGUNDOS = 10_000L
        const val STOP_TIMEOUT_MILISEGUNDOS = 5_000L
        const val MAXIMO_CARACTERES_BUSQUEDA = 100
    }
}
