package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.NuevoAlimentoConsumido
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionAlumnoRepository
import com.glasser.android.feature.nutricion.domain.RegistroComidaRepository
import com.glasser.android.navigation.ARGUMENTO_COMIDA_PLANIFICADA_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToLong
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** La comida [nombre] quedó registrada como [registroId]: Nutrición ofrece deshacerla. */
data class ComidaGuardada(val registroId: String, val nombre: String)

/**
 * Registrar comida (docs/diseno/nutricion.md 4): ajustar las cantidades de la comida de hoy, quitar un alimento o
 * describirla como libre. El alumno no elige la modalidad: se deduce de lo que hizo ([modalidadDeducida]) y solo
 * "Libre" es una elección. Guardar escribe en Room y en la cola de salida y nunca espera a la red (regla 2).
 * Depende solo de interfaces del dominio.
 */
@HiltViewModel
class RegistrarComidaViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val planRepository: PlanAlimentacionAlumnoRepository,
    private val registroRepository: RegistroComidaRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    // Se lee el argumento de la ruta por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val comidaId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_COMIDA_PLANIFICADA_ID))

    private val _uiState = MutableStateFlow<RegistrarComidaUiState>(RegistrarComidaUiState.Cargando)
    val uiState: StateFlow<RegistrarComidaUiState> = _uiState.asStateFlow()

    private val _guardada = Channel<ComidaGuardada>(Channel.BUFFERED)

    /** La comida guardada, una sola vez por cada guardado exitoso. */
    val guardada: Flow<ComidaGuardada> = _guardada.receiveAsFlow()

    init {
        viewModelScope.launch { cargar() }
    }

    /** El chip "Con alimentos" o "Libre". Cambiar de uno al otro no pierde lo cargado en ninguno. */
    fun onModoChange(libre: Boolean) = editar { copy(libre = libre, errorAlGuardar = false) }

    fun onCantidadChange(clave: String, texto: String) = editarAlimento(clave) {
        copy(cantidadTexto = texto.take(LARGO_MAXIMO_DE_LA_CANTIDAD))
    }

    /** El stepper: [valor] llega en la unidad visible (gramos o porciones) y se muestra como lo hubiera tipeado el alumno. */
    fun onCantidadPaso(clave: String, valor: Double) = editarAlimento(clave) {
        copy(cantidadTexto = formatearCentesimas((valor * 100).roundToLong()))
    }

    /** "Quitar": saca el alimento al instante y el `Snackbar` ofrece volver a ponerlo. */
    fun onQuitar(clave: String) = editar {
        val posicion = alimentos.indexOfFirst { it.clave == clave }
        if (posicion < 0) {
            this
        } else {
            copy(
                alimentos = alimentos.filterIndexed { indice, _ -> indice != posicion },
                quitado = AlimentoQuitado(alimentos[posicion], posicion),
                errorAlGuardar = false,
            )
        }
    }

    /** "Deshacer" de "Quitaste {A}": el alimento vuelve a su lugar con la cantidad que tenía. */
    fun onDeshacerQuitar() = editar {
        val quitado = quitado ?: return@editar this
        val lugar = quitado.posicion.coerceAtMost(alimentos.size)
        copy(
            alimentos = alimentos.toMutableList().apply { add(lugar, quitado.alimento) },
            quitado = null,
            errorAlGuardar = false,
        )
    }

    /** El `Snackbar` de [clave] se cerró solo: ese alimento ya no se ofrece. Si mientras tanto se quitó otro, no lo toca. */
    fun onQuitadoDescartado(clave: String) = editar {
        if (quitado?.alimento?.clave == clave) copy(quitado = null) else this
    }

    /**
     * El alumno eligió [alimento] en la Búsqueda, el escáner o la Carga manual (spec 4.7). Con [reemplazaClave] cambia
     * ese alimento de la comida, en su lugar y heredando su cantidad; sin ella lo suma al final. Un alimento que ya
     * está en la comida no se repite: el backend no lo admite (D-101).
     */
    fun onAlimentoElegido(alimento: Alimento, reemplazaClave: String?, origen: OrigenDelAlimento) = editar {
        val reemplazado = alimentos.firstOrNull { it.clave == reemplazaClave }
        if (reemplazado?.base?.alimentoId == alimento.id) return@editar copy(aviso = null)
        if (alimentos.any { it.base.alimentoId == alimento.id }) return@editar copy(aviso = AvisoDeAlimento.YaEstaba(alimento.nombre))
        val nuevo = AlimentoEnEdicion.deAlimento(alimento, reemplazado) ?: return@editar this
        val aviso = when {
            reemplazado != null -> AvisoDeAlimento.Cambiado(reemplazado.base.nombre, alimento.nombre)
            origen == OrigenDelAlimento.CARGADO_A_MANO -> AvisoDeAlimento.GuardadoYAgregado(alimento.nombre)
            else -> AvisoDeAlimento.Agregado(alimento.nombre)
        }
        copy(
            alimentos = if (reemplazado == null) alimentos + nuevo else alimentos.map { if (it === reemplazado) nuevo else it },
            aviso = aviso,
            errorAlGuardar = false,
        )
    }

    /** El `Snackbar` del aviso ya se mostró. */
    fun onAvisoMostrado() = editar { copy(aviso = null) }

    /** "Volver a lo asignado": restaura los alimentos y las cantidades del plan. */
    fun onVolverALoAsignado() = editar {
        copy(alimentos = planificados.map(AlimentoEnEdicion::de), quitado = null, errorAlGuardar = false)
    }

    fun onTextoLibreChange(texto: String) = editar {
        copy(textoLibre = texto.take(LARGO_MAXIMO_DE_LA_COMIDA_LIBRE), errorAlGuardar = false)
    }

    /** Atrás o cerrar con cambios sin guardar: se pregunta antes de descartar (spec 4.7). */
    fun onPedirSalida() = editar { copy(confirmandoSalida = true) }

    /** "Seguir editando". */
    fun onSeguirEditando() = editar { copy(confirmandoSalida = false) }

    /** "Guardar comida". Ignora el toque si no se puede guardar o si ya se está guardando. */
    fun onGuardar() {
        val contenido = _uiState.value as? RegistrarComidaUiState.Contenido ?: return
        if (!contenido.puedeGuardar) return
        // Se marca antes de lanzar: un segundo toque en el mismo cuadro ya encuentra "guardando".
        _uiState.value = contenido.copy(guardando = true, errorAlGuardar = false)
        viewModelScope.launch {
            val modalidad = if (contenido.libre) {
                ModalidadDeComida.LIBRE
            } else {
                modalidadDeducida(contenido.planificados, contenido.alimentos)
            }
            val alimentos = contenido.alimentos.mapNotNull { alimento ->
                alimento.cantidadCentesimas?.let { NuevoAlimentoConsumido(alimento.base.alimentoId, alimento.base.porcionId, it) }
            }.takeIf { modalidad == ModalidadDeComida.EDITADO || modalidad == ModalidadDeComida.REEMPLAZADO }
            registroRepository.registrar(
                comidaPlanificadaId = comidaId,
                fecha = hoy(),
                modalidad = modalidad,
                alimentos = alimentos,
                descripcion = contenido.textoLibre.trim().takeIf { modalidad == ModalidadDeComida.LIBRE },
            ).fold(
                // Se queda en "guardando": la pantalla se cierra y no hay nada más que tocar.
                onSuccess = { registroId -> _guardada.send(ComidaGuardada(registroId, contenido.comidaNombre)) },
                onFailure = { _uiState.update { estado -> estado.conErrorAlGuardar() } },
            )
        }
    }

    private suspend fun cargar() {
        val comida = planRepository.observarDia(DiaDeLaSemana.de(hoy())).first()
            ?.dia?.comidas?.firstOrNull { it.id == comidaId }
        _uiState.value = if (comida == null) {
            RegistrarComidaUiState.NoDisponible
        } else {
            RegistrarComidaUiState.Contenido(
                comidaId = comida.id,
                comidaNombre = comida.nombre,
                asignado = comida.asignado,
                planificados = comida.alimentos,
                alimentos = comida.alimentos.map(AlimentoEnEdicion::de),
            )
        }
    }

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()

    private fun editar(cambio: RegistrarComidaUiState.Contenido.() -> RegistrarComidaUiState.Contenido) {
        _uiState.update { estado ->
            if (estado is RegistrarComidaUiState.Contenido && !estado.guardando) estado.cambio() else estado
        }
    }

    private fun editarAlimento(clave: String, cambio: AlimentoEnEdicion.() -> AlimentoEnEdicion) = editar {
        copy(
            alimentos = alimentos.map { if (it.clave == clave && it.editable) it.cambio() else it },
            errorAlGuardar = false,
        )
    }

    private fun RegistrarComidaUiState.conErrorAlGuardar(): RegistrarComidaUiState =
        if (this is RegistrarComidaUiState.Contenido) copy(guardando = false, errorAlGuardar = true) else this
}
