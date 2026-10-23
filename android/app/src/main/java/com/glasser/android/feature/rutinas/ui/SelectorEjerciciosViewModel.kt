package com.glasser.android.feature.rutinas.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Qué muestra el selector (pantalla C). */
enum class VistaSelector { Cargando, CatalogoVacio, Error, SinResultados, Lista }

/**
 * Estado del selector de ejercicios. [ejercicios] es `null` hasta que llega la primera lectura de
 * la copia local; [hayCopiaLocal] dice si el catálogo local tiene algo, sin filtros. Una falla de
 * [EjercicioRepository.sincronizar] es [errorSincro]: con copia local solo se avisa, sin copia es
 * un error de pantalla completa.
 */
data class SelectorEjerciciosUiState(
    val texto: String = "",
    val grupoSeleccionadoId: String? = null,
    val grupos: List<GrupoMuscular> = emptyList(),
    val ejercicios: List<Ejercicio>? = null,
    val hayCopiaLocal: Boolean? = null,
    val sincronizando: Boolean = false,
    val sincronizoAlgunaVez: Boolean = false,
    val errorSincro: ErrorDeCatalogo? = null,
) {
    val hayFiltros: Boolean get() = texto.isNotBlank() || grupoSeleccionadoId != null

    val vista: VistaSelector
        get() = when {
            ejercicios == null || hayCopiaLocal == null -> VistaSelector.Cargando
            !hayCopiaLocal && (sincronizando || !sincronizoAlgunaVez) -> VistaSelector.Cargando
            !hayCopiaLocal && errorSincro != null -> VistaSelector.Error
            !hayCopiaLocal -> VistaSelector.CatalogoVacio
            ejercicios.isEmpty() -> VistaSelector.SinResultados
            else -> VistaSelector.Lista
        }
}

/**
 * ViewModel del selector de ejercicios (pantalla C). Se comparte por el grafo del constructor para
 * que el texto y el grupo elegidos se recuerden al volver a abrirlo dentro del mismo borrador. La
 * lista sale siempre de la copia local del catálogo; [sincronizar] la refresca desde el backend.
 */
@HiltViewModel
class SelectorEjerciciosViewModel @Inject constructor(
    private val repositorio: EjercicioRepository,
) : ViewModel() {

    private val texto = MutableStateFlow("")
    private val grupoId = MutableStateFlow<String?>(null)
    private val sincronizacion = MutableStateFlow(Sincronizacion())
    private var trabajoSincronizacion: Job? = null

    private data class Sincronizacion(
        val enCurso: Boolean = false,
        val intentada: Boolean = false,
        val error: ErrorDeCatalogo? = null,
    )

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val ejercicios = combine(
        // Vaciar el campo busca al instante; tipear espera a que el coach deje de escribir.
        texto.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILISEGUNDOS }.distinctUntilChanged(),
        grupoId,
    ) { t, g -> t to g }
        .flatMapLatest { (t, g) -> repositorio.buscar(t, g) }
        .map<List<Ejercicio>, List<Ejercicio>?> { it }
        .onStart { emit(null) }

    private val hayCopiaLocal = repositorio.buscar("", null)
        .map<List<Ejercicio>, Boolean?> { it.isNotEmpty() }
        .distinctUntilChanged()
        .onStart { emit(null) }

    val uiState: StateFlow<SelectorEjerciciosUiState> = combine(
        texto,
        grupoId,
        repositorio.gruposMusculares(),
        ejercicios,
        hayCopiaLocal,
    ) { t, g, grupos, lista, hayCopia ->
        SelectorEjerciciosUiState(
            texto = t,
            grupoSeleccionadoId = g,
            grupos = grupos,
            ejercicios = lista,
            hayCopiaLocal = hayCopia,
        )
    }.combine(sincronizacion) { estado, sync ->
        estado.copy(
            sincronizando = sync.enCurso,
            sincronizoAlgunaVez = sync.intentada,
            errorSincro = sync.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILISEGUNDOS), SelectorEjerciciosUiState())

    fun onTextoChange(nuevo: String) {
        texto.value = nuevo.take(MAXIMO_CARACTERES_BUSQUEDA)
    }

    /** Elige un grupo; tocar el que ya está elegido, o "Todos" (`null`), lo deselecciona. */
    fun onGrupoChange(id: String?) {
        grupoId.update { actual -> if (id == actual) null else id }
    }

    fun limpiarFiltros() {
        texto.value = ""
        grupoId.value = null
    }

    /**
     * Trae el catálogo del backend. Se llama al abrir el selector y desde "reintentar". Nunca deja
     * la pantalla esperando: pasados [TOPE_ESPERA_MILISEGUNDOS] se toma como falta de conexión.
     */
    fun sincronizar() {
        if (trabajoSincronizacion?.isActive == true) return
        sincronizacion.update { it.copy(enCurso = true, error = null) }
        trabajoSincronizacion = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_ESPERA_MILISEGUNDOS) { repositorio.sincronizar() }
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
