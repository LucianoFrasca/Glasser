package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Espera sin teclear antes de sumar los resultados del servidor (spec 5.6). Lo local no espera. */
internal const val ANTIRREBOTE_DE_LA_BUSQUEDA_MS = 300L

/** Lo más que se espera al servidor: pasado esto se avisa y se sigue con lo local (spec 5.6). */
internal const val TOPE_DE_LA_BUSQUEDA_EN_LINEA_MS = 5_000L

/**
 * Búsqueda de alimentos (docs/diseno/nutricion.md 5). Lo local manda: los resultados salen de Room en cuanto se
 * escribe y la red, tras [ANTIRREBOTE_DE_LA_BUSQUEDA_MS] sin teclear, solo suma alimentos que Room vuelve a emitir.
 * Depende solo de interfaces del dominio. No registra ni guarda lo que se escribe (datos de salud, regla 9).
 */
@HiltViewModel
class BuscarAlimentoViewModel @Inject constructor(
    private val alimentos: AlimentoRepository,
    private val conectividad: Conectividad,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BuscarAlimentoUiState(sinConexion = !conectividad.hayConexion()))
    val uiState: StateFlow<BuscarAlimentoUiState> = _uiState.asStateFlow()

    private val textoBuscado = MutableStateFlow("")
    private var busquedaEnLinea: Job? = null
    private var paginaTraida = 0

    init {
        viewModelScope.launch { alimentos.observarDeTuPlan().collect { lista -> _uiState.update { it.copy(deTuPlan = lista) } } }
        viewModelScope.launch { alimentos.observarUsadosAntes().collect { lista -> _uiState.update { it.copy(usadosAntes = lista) } } }
        viewModelScope.launch { resultadosLocales() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun resultadosLocales() {
        textoBuscado
            .flatMapLatest { texto ->
                if (texto.length >= MINIMO_DE_LETRAS_PARA_BUSCAR) alimentos.buscar(texto) else flowOf(emptyList())
            }
            .collect { lista -> _uiState.update { it.copy(resultados = lista) } }
    }

    /** Cada letra actualiza lo local al instante y reinicia la espera de la red. */
    fun onTextoChange(nuevo: String) {
        val texto = nuevo.take(LARGO_MAXIMO_DE_LA_BUSQUEDA)
        if (texto == _uiState.value.texto) return
        busquedaEnLinea?.cancel()
        paginaTraida = 0
        val limpio = texto.trim()
        textoBuscado.value = limpio
        val consultaEnLinea = limpio.length >= MINIMO_DE_LETRAS_PARA_BUSCAR
        val hayConexion = conectividad.hayConexion()
        _uiState.update {
            it.copy(
                texto = texto,
                buscandoEnLinea = consultaEnLinea && hayConexion,
                errorEnLinea = false,
                hayMas = false,
                cargandoMas = false,
                sinConexion = !hayConexion,
            )
        }
        if (consultaEnLinea && hayConexion) {
            busquedaEnLinea = viewModelScope.launch {
                delay(ANTIRREBOTE_DE_LA_BUSQUEDA_MS)
                traerPagina(limpio, 0)
            }
        }
    }

    /** La "✕" del campo. */
    fun onLimpiar() = onTextoChange("")

    /** "Ver más resultados": la página siguiente o, si la última falló, la misma de nuevo. */
    fun onVerMas() {
        val estado = _uiState.value
        if (!estado.hayMas || estado.cargandoMas) return
        _uiState.update { it.copy(cargandoMas = true, errorEnLinea = false) }
        busquedaEnLinea = viewModelScope.launch { traerPagina(estado.texto.trim(), paginaTraida + 1) }
    }

    private suspend fun traerPagina(texto: String, pagina: Int) {
        val resultado = withTimeoutOrNull(TOPE_DE_LA_BUSQUEDA_EN_LINEA_MS) { alimentos.buscarEnLinea(texto, pagina) }
        val traida = resultado?.getOrNull()
        if (traida != null) paginaTraida = traida.pagina
        _uiState.update { estado ->
            estado.copy(
                buscandoEnLinea = false,
                cargandoMas = false,
                hayMas = traida?.hayMas ?: estado.hayMas,
                errorEnLinea = traida == null && resultado?.exceptionOrNull() !is ErrorDeAlimento.SinConexion,
                sinConexion = estado.sinConexion || resultado?.exceptionOrNull() is ErrorDeAlimento.SinConexion,
            )
        }
    }
}
