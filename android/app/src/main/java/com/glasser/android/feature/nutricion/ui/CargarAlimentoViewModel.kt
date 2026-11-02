package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.ErrorDeCargaDeAlimento
import com.glasser.android.feature.nutricion.domain.LimitesAlimento
import com.glasser.android.navigation.ARGUMENTO_CODIGO_DE_BARRAS
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Dígitos y separador de un valor nutricional: más largo no entra en 0 a 10.000. */
private const val LARGO_MAXIMO_DEL_VALOR = 10

/** El alimento que quedó elegido al terminar la Carga manual, y de dónde salió. */
data class AlimentoCargado(val alimento: Alimento, val origen: OrigenDelAlimento)

/**
 * Carga manual de un alimento (docs/diseno/nutricion.md 7). Guarda en línea (`AlimentoRepository.crear`) y
 * conserva todo lo escrito ante cualquier falla. Depende solo de interfaces del dominio. No registra lo escrito.
 */
@HiltViewModel
class CargarAlimentoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val alimentos: AlimentoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CargarAlimentoUiState(FormularioDeAlimento(codigo = savedStateHandle.get<String>(ARGUMENTO_CODIGO_DE_BARRAS).orEmpty())),
    )
    val uiState: StateFlow<CargarAlimentoUiState> = _uiState.asStateFlow()

    private val _cargado = Channel<AlimentoCargado>(Channel.BUFFERED)

    /** El alimento guardado (o el que ya estaba), una vez. */
    val cargado: Flow<AlimentoCargado> = _cargado.receiveAsFlow()

    private val _foco = Channel<CampoDeAlimento>(Channel.BUFFERED)

    /** El campo que tiene que tomar el foco: el primero con error. */
    val foco: Flow<CampoDeAlimento> = _foco.receiveAsFlow()

    fun onCampoChange(campo: CampoDeAlimento, texto: String) = editar {
        val limpio = when (campo) {
            CampoDeAlimento.NOMBRE -> texto.take(LimitesAlimento.NOMBRE_MAX)
            CampoDeAlimento.MARCA -> texto.take(LimitesAlimento.MARCA_MAX)
            CampoDeAlimento.CODIGO -> texto.filter(Char::isDigit).take(LARGO_MAXIMO_DEL_CODIGO)
            else -> texto.take(LARGO_MAXIMO_DEL_VALOR)
        }
        copy(
            formulario = formulario.con(campo, limpio),
            codigoYaCargado = codigoYaCargado && campo != CampoDeAlimento.CODIGO,
            sinConexion = false,
            errorAlGuardar = false,
        )
    }

    /** El alumno dejó [campo]: desde ahora se ve su error (spec 7.6). */
    fun onCampoSalio(campo: CampoDeAlimento) = editar { copy(tocados = tocados + campo) }

    /** "Guardar alimento". Con errores no consulta nada: marca los campos y manda el foco al primero. */
    fun onGuardar() {
        val estado = _uiState.value
        if (!estado.puedeGuardar) return
        val primerError = estado.formulario.errores().keys.minOrNull()
        val nuevo = estado.formulario.aNuevoAlimento()
        if (primerError != null || nuevo == null) {
            _uiState.update { it.copy(intentoDeGuardar = true) }
            primerError?.let { _foco.trySend(it) }
            return
        }
        _uiState.update { it.copy(guardando = true, sinConexion = false, errorAlGuardar = false, codigoYaCargado = false) }
        viewModelScope.launch {
            alimentos.crear(nuevo).fold(
                // Queda en "guardando": la pantalla se cierra al recibirlo.
                onSuccess = { _cargado.send(AlimentoCargado(it, OrigenDelAlimento.CARGADO_A_MANO)) },
                onFailure = { error ->
                    _uiState.update { it.conFalla(error) }
                    if (error is ErrorDeCargaDeAlimento.CodigoYaCargado) _foco.trySend(CampoDeAlimento.CODIGO)
                },
            )
        }
    }

    /** "Usar el que ya cargaste": en lugar de crear otro, se elige el alimento que ya tiene ese código. */
    fun onUsarElQueYaCargaste() {
        val estado = _uiState.value
        if (!estado.codigoYaCargado || estado.guardando) return
        _uiState.update { it.copy(guardando = true, errorAlGuardar = false) }
        viewModelScope.launch {
            alimentos.porCodigoDeBarras(estado.formulario.codigo.trim()).fold(
                onSuccess = { _cargado.send(AlimentoCargado(it, OrigenDelAlimento.ENCONTRADO)) },
                onFailure = { _uiState.update { actual -> actual.copy(guardando = false, errorAlGuardar = true) } },
            )
        }
    }

    /** Atrás con lo escrito: se pregunta antes de descartar (spec 7.6). */
    fun onPedirSalida() = editar { copy(confirmandoSalida = true) }

    fun onSeguirEditando() = editar { copy(confirmandoSalida = false) }

    private fun CargarAlimentoUiState.conFalla(error: Throwable): CargarAlimentoUiState = when (error) {
        is ErrorDeCargaDeAlimento.SinConexion -> copy(guardando = false, sinConexion = true)
        is ErrorDeCargaDeAlimento.CodigoYaCargado -> copy(guardando = false, codigoYaCargado = true)
        else -> copy(guardando = false, errorAlGuardar = true)
    }

    private fun editar(cambio: CargarAlimentoUiState.() -> CargarAlimentoUiState) {
        _uiState.update { if (it.guardando) it else it.cambio() }
    }
}
