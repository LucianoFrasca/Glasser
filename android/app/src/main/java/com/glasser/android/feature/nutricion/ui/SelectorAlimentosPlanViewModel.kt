package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Espera sin teclear antes de buscar (spec 6.3). */
internal const val ANTIRREBOTE_DEL_SELECTOR_MS = 300L

/** Lo más que se espera a una página de resultados (spec 6.3). */
internal const val TIEMPO_MAXIMO_DE_LA_BUSQUEDA_MS = 10_000L

/** Lo más largo que admite el campo: el límite del backend (`BusquedaInvalida`). */
internal const val LARGO_MAXIMO_DEL_SELECTOR = 100

/**
 * Qué muestra el selector de alimentos del plan. Los [resultados] anteriores se mantienen mientras llegan los nuevos
 * ([buscando]) y también ante un [error]: la búsqueda necesita red, pero nunca deja la pantalla en blanco.
 *
 * @property texto lo que escribió el coach; sin texto no se consulta nada.
 * @property hayMas el servidor tiene otra página para "Ver más resultados".
 * @property cargandoMas se está trayendo esa página.
 * @property error la última consulta falló: [ErrorDeBusqueda.SinConexion] o [ErrorDeBusqueda.Otro].
 */
data class SelectorAlimentosPlanUiState(
    val texto: String = "",
    val resultados: List<Alimento> = emptyList(),
    val buscando: Boolean = false,
    val cargandoMas: Boolean = false,
    val hayMas: Boolean = false,
    val error: ErrorDeBusqueda? = null,
) {
    /** Hay texto para buscar: se muestran resultados en lugar de la instrucción inicial. */
    val hayBusqueda: Boolean get() = texto.isNotBlank()

    /** La búsqueda terminó bien y no hay nada que mostrar. */
    val sinResultados: Boolean get() = hayBusqueda && !buscando && error == null && resultados.isEmpty()
}

/** Por qué falló la búsqueda: sin red o cualquier otro motivo. */
enum class ErrorDeBusqueda { SinConexion, Otro }

/**
 * ViewModel del selector de alimentos del constructor del plan (pantalla D, spec 6). Vive en el grafo del
 * constructor: el texto y los resultados se conservan al volver mientras dure el borrador (spec 6.4). Es solo en
 * línea: depende de la interfaz de repositorio del dominio y no guarda lo que se escribe (regla 9).
 */
@HiltViewModel
class SelectorAlimentosPlanViewModel @Inject constructor(
    private val planRepository: PlanAlimentacionCoachRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SelectorAlimentosPlanUiState())
    val uiState: StateFlow<SelectorAlimentosPlanUiState> = _uiState.asStateFlow()

    private var busqueda: Job? = null
    private var paginaTraida = 0
    private var paginaPedida = 0

    /** Cada letra reinicia la espera; con el campo vacío se vuelve a la instrucción inicial. */
    fun onTextoChange(nuevo: String) {
        val texto = nuevo.take(LARGO_MAXIMO_DEL_SELECTOR)
        if (texto == _uiState.value.texto) return
        busqueda?.cancel()
        if (texto.isBlank()) {
            _uiState.value = SelectorAlimentosPlanUiState(texto = texto)
            return
        }
        _uiState.update { it.copy(texto = texto, buscando = true, cargandoMas = false, error = null) }
        busqueda = viewModelScope.launch {
            delay(ANTIRREBOTE_DEL_SELECTOR_MS)
            traerPagina(texto.trim(), pagina = 0)
        }
    }

    /** La "x" del campo. */
    fun onLimpiar() = onTextoChange("")

    /** `ImeAction.Search` y "Reintentar": busca ya, sin esperar. */
    fun buscarAhora() {
        val estado = _uiState.value
        if (!estado.hayBusqueda) return
        busqueda?.cancel()
        _uiState.update { it.copy(buscando = true, cargandoMas = false, error = null) }
        busqueda = viewModelScope.launch { traerPagina(estado.texto.trim(), pagina = 0) }
    }

    /** "Reintentar" tras un error: pide otra vez la misma página que falló. */
    fun reintentar() {
        val estado = _uiState.value
        if (!estado.hayBusqueda || estado.error == null) return
        val pagina = paginaPedida
        _uiState.update { it.copy(buscando = pagina == 0, cargandoMas = pagina > 0, error = null) }
        busqueda = viewModelScope.launch { traerPagina(estado.texto.trim(), pagina) }
    }

    /** "Ver más resultados": la página siguiente, o la misma de nuevo si la última falló. */
    fun onVerMas() {
        val estado = _uiState.value
        if (!estado.hayMas || estado.cargandoMas || estado.buscando) return
        _uiState.update { it.copy(cargandoMas = true, error = null) }
        busqueda = viewModelScope.launch { traerPagina(estado.texto.trim(), paginaTraida + 1) }
    }

    private suspend fun traerPagina(texto: String, pagina: Int) {
        paginaPedida = pagina
        val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_DE_LA_BUSQUEDA_MS) { planRepository.buscarAlimentos(texto, pagina) }
        val traida = resultado?.getOrNull()
        if (traida != null) paginaTraida = traida.pagina
        _uiState.update { estado ->
            if (traida == null) {
                estado.copy(
                    buscando = false,
                    cargandoMas = false,
                    error = if (resultado?.exceptionOrNull() is ErrorDeAlimento.SinConexion) ErrorDeBusqueda.SinConexion else ErrorDeBusqueda.Otro,
                )
            } else {
                val anteriores = if (pagina == 0) emptyList() else estado.resultados
                val vistos = anteriores.mapTo(mutableSetOf()) { it.id }
                estado.copy(
                    resultados = anteriores + traida.alimentos.filter { vistos.add(it.id) },
                    hayMas = traida.hayMas,
                    buscando = false,
                    cargandoMas = false,
                    error = null,
                )
            }
        }
    }
}
