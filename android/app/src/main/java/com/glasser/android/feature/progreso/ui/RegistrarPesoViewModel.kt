package com.glasser.android.feature.progreso.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Nombre del argumento de la ruta de Registrar peso: el día a cambiar (ISO), o ausente para registrar uno nuevo. */
internal const val ARGUMENTO_FECHA_DEL_PESO = "fecha"

/**
 * ViewModel de Registrar peso. El campo arranca con el último peso (o vacío si no hay ninguno) y "Hoy"; con
 * [ARGUMENTO_FECHA_DEL_PESO] arranca en ese día con su valor, para cambiarlo. Guardar escribe en Room y en la cola sin
 * esperar a la red y reemplaza el peso que ya hubiera ese día. Un segundo toque mientras se guarda no hace nada. Los
 * kg nunca se loguean.
 */
@HiltViewModel
class RegistrarPesoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repositorio: ProgresoRepository,
    private val conectividad: Conectividad,
    private val reloj: () -> Instant,
) : ViewModel() {

    // El argumento se lee por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val fechaPedida: String? = savedStateHandle.get<String>(ARGUMENTO_FECHA_DEL_PESO)

    private val _uiState = MutableStateFlow(RegistrarPesoUiState(hoy = hoy()))
    val uiState: StateFlow<RegistrarPesoUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<EventoDeRegistrarPeso>(Channel.BUFFERED)

    /** El guardado exitoso, una sola vez. */
    val eventos: Flow<EventoDeRegistrarPeso> = _eventos.receiveAsFlow()

    private var historialDecimasPorDia: Map<LocalDate, Int> = emptyMap()

    init {
        viewModelScope.launch {
            repositorio.observarPeso().collect { progreso ->
                historialDecimasPorDia = progreso.historial.associate { it.fecha to it.decimasKg }
                val ultimo = progreso.actual?.decimasKg
                _uiState.update { estado ->
                    if (!estado.cargado) precargar(estado, ultimo) else estado.copy(
                        ultimoPesoDecimas = ultimo,
                        pesoDelDia = historialDecimasPorDia[estado.fecha],
                    )
                }
            }
        }
    }

    private fun precargar(estado: RegistrarPesoUiState, ultimo: Int?): RegistrarPesoUiState {
        val fecha = fechaPedida?.let(::parsearFecha)?.takeIf { it in estado.dias } ?: estado.hoy
        val delDia = historialDecimasPorDia[fecha]
        // Para cambiar un día se parte de su valor; para uno nuevo, del último peso.
        val inicial = (if (fechaPedida != null) delDia else null) ?: ultimo
        return estado.copy(
            fecha = fecha,
            texto = inicial?.let(::formatearKg).orEmpty(),
            cargado = true,
            pesoDelDia = delDia,
            ultimoPesoDecimas = ultimo,
        )
    }

    /** El alumno escribió en el campo. */
    fun onPesoChange(texto: String) {
        _uiState.update { it.copy(texto = texto.take(LARGO_MAXIMO_DEL_PESO), errorAlGuardar = false) }
    }

    /** El stepper: [kg] es el valor nuevo. */
    fun onPesoPaso(kg: Double) {
        val decimas = (kg * 10).roundToInt()
        _uiState.update { it.copy(texto = formatearKg(decimas), errorAlGuardar = false) }
    }

    /** Eligió un día del selector o un chip. Un día fuera de los 7 permitidos se ignora. */
    fun onFechaChange(fecha: LocalDate) {
        _uiState.update {
            if (fecha !in it.dias) it else it.copy(fecha = fecha, pesoDelDia = historialDecimasPorDia[fecha])
        }
    }

    /** "Guardar peso". */
    fun onGuardar() {
        val estado = _uiState.value
        val valido = estado.peso as? PesoIngresado.Valido
        if (!estado.puedeGuardar || valido == null) return
        _uiState.update { it.copy(guardando = true, errorAlGuardar = false) }
        viewModelScope.launch {
            val resultado = repositorio.registrarPeso(estado.fecha, BigDecimal.valueOf(valido.decimas.toLong(), 1))
            if (resultado.isSuccess) {
                // Queda en "guardando": la pantalla se cierra al recibirlo y no hay nada más que tocar.
                _eventos.send(EventoDeRegistrarPeso.Guardado(sinConexion = !conectividad.hayConexion()))
            } else {
                _uiState.update { it.copy(guardando = false, errorAlGuardar = true) }
            }
        }
    }

    private fun parsearFecha(texto: String): LocalDate? = try {
        LocalDate.parse(texto)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()
}
