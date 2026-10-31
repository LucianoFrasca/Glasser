package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.esCodigoDeBarrasValido
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Sin leer nada pasado este tiempo, la ayuda sugiere prender la linterna (spec 6.6). */
internal const val ESPERA_POR_POCA_LUZ_MS = 4_000L

/** Lo más que se espera al servidor por un código nuevo: pasado esto se ofrece cargarlo a mano (spec 6.6). */
internal const val TOPE_DE_LA_BUSQUEDA_POR_CODIGO_MS = 5_000L

/**
 * Escáner de código de barras (docs/diseno/nutricion.md 6). La lectura es automática: la cámara avisa con
 * [onCodigoLeido] y, mientras se consulta un código, ignora las demás lecturas. Un código que el celular ya conoce
 * se resuelve sin red; uno nuevo espera como máximo [TOPE_DE_LA_BUSQUEDA_POR_CODIGO_MS]. La cámara en sí no está
 * acá: depende de Android y vive en la pantalla. Nunca guarda ni registra los códigos leídos.
 */
@HiltViewModel
class EscanerViewModel @Inject constructor(
    private val alimentos: AlimentoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EscanerUiState())
    val uiState: StateFlow<EscanerUiState> = _uiState.asStateFlow()

    private val _encontrado = Channel<Alimento>(Channel.BUFFERED)

    /** El alimento del código, una sola vez por cada código conocido. */
    val encontrado: Flow<Alimento> = _encontrado.receiveAsFlow()

    private var espera: Job? = null
    private var busqueda: Job? = null

    init {
        esperarPorPocaLuz()
    }

    /** Un código que leyó la cámara. Se ignora si ya se está procesando otro o si no tiene el formato de un código de barras. */
    fun onCodigoLeido(codigo: String) {
        val estado = _uiState.value
        if (estado.etapa != EtapaDelEscaneo.Apuntando || estado.escribiendoCodigo) return
        if (!esCodigoDeBarrasValido(codigo)) return
        buscar(codigo)
    }

    /** El botón de la linterna. */
    fun onLinternaChange() = _uiState.update { it.copy(linterna = !it.linterna) }

    /** "Escribir el código". */
    fun onEscribirCodigo() = _uiState.update { it.copy(escribiendoCodigo = true, codigoEscrito = "", codigoEscritoInvalido = false) }

    fun onCodigoEscritoChange(texto: String) = _uiState.update {
        it.copy(codigoEscrito = texto.filter(Char::isDigit).take(LARGO_MAXIMO_DEL_CODIGO), codigoEscritoInvalido = false)
    }

    /** "Cancelar" del diálogo. */
    fun onCerrarEscribir() = _uiState.update { it.copy(escribiendoCodigo = false, codigoEscritoInvalido = false) }

    /** "Buscar" del diálogo: valida el formato antes de consultar (spec 6.7). */
    fun onBuscarCodigoEscrito() {
        val codigo = _uiState.value.codigoEscrito
        if (!esCodigoDeBarrasValido(codigo)) {
            _uiState.update { it.copy(codigoEscritoInvalido = true) }
            return
        }
        _uiState.update { it.copy(escribiendoCodigo = false) }
        buscar(codigo)
    }

    /** "Cancelar" mientras se busca: vuelve a apuntar. */
    fun onCancelar() = volverAApuntar()

    /** "Escanear otro". */
    fun onEscanearOtro() = volverAApuntar()

    private fun volverAApuntar() {
        busqueda?.cancel()
        _uiState.update { it.copy(etapa = EtapaDelEscaneo.Apuntando, pocaLuz = false) }
        esperarPorPocaLuz()
    }

    private fun buscar(codigo: String) {
        espera?.cancel()
        _uiState.update { it.copy(etapa = EtapaDelEscaneo.Buscando, pocaLuz = false) }
        busqueda = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_LA_BUSQUEDA_POR_CODIGO_MS) { alimentos.porCodigoDeBarras(codigo) }
            val alimento = resultado?.getOrNull()
            if (alimento != null) {
                // Queda en "buscando": la pantalla se cierra al recibirlo y no hay nada más que tocar.
                _encontrado.send(alimento)
                return@launch
            }
            val etapa = when (resultado?.exceptionOrNull()) {
                is ErrorDeAlimento.NoEncontrado -> EtapaDelEscaneo.Desconocido(codigo)
                is ErrorDeAlimento.SinConexion -> EtapaDelEscaneo.SinConexion(codigo)
                else -> EtapaDelEscaneo.ErrorDeBusqueda(codigo)
            }
            _uiState.update { it.copy(etapa = etapa) }
        }
    }

    private fun esperarPorPocaLuz() {
        espera?.cancel()
        espera = viewModelScope.launch {
            delay(ESPERA_POR_POCA_LUZ_MS)
            _uiState.update { if (it.etapa == EtapaDelEscaneo.Apuntando) it.copy(pocaLuz = true) else it }
        }
    }
}
