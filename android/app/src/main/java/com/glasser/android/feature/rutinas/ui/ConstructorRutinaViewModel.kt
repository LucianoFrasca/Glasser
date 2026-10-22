package com.glasser.android.feature.rutinas.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel del constructor de rutinas (pantallas A, B y D), compartido por todo el grafo del
 * constructor: el borrador sobrevive a la rotación y a los cambios de pantalla, y se descarta
 * cuando el coach sale del grafo. Depende solo del repositorio de alumnos (para el nombre) porque
 * en esta parte nada se guarda: el borrador es puro estado en memoria.
 */
@HiltViewModel
class ConstructorRutinaViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConstructorRutinaUiState())
    val uiState: StateFlow<ConstructorRutinaUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<RutinaEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    private var alumnoId: String? = null

    /** Borrador de antes de la última baja, para "deshacer". Cualquier otro cambio lo invalida. */
    private var borradorAntesDeQuitar: BorradorRutina? = null

    /** Empieza a observar al alumno para mostrar su nombre. Idempotente por alumno. */
    fun iniciar(id: String) {
        if (alumnoId == id) return
        alumnoId = id
        viewModelScope.launch {
            alumnoRepository.alumno(id).collect { alumno ->
                _uiState.update { it.copy(nombreAlumno = alumno?.nombre) }
            }
        }
    }

    // ---- Pantalla A: días ----

    /** Agrega "Día N" al final y lo deja abierto. `false` si ya se llegó al tope. */
    fun agregarDia(): Boolean {
        if (!_uiState.value.puedeAgregarDia) return false
        modificar { estado ->
            val nombre = nombreDeDiaPorDefecto(estado.borrador.dias.map { it.nombre })
            estado.copy(
                borrador = BorradorRutina(estado.borrador.dias + BorradorDia(nombre)),
                diaActual = estado.borrador.dias.size,
                nombreDiaTexto = "",
            )
        }
        return true
    }

    fun abrirDia(indice: Int) {
        modificar { estado ->
            val dia = estado.borrador.dias.getOrNull(indice) ?: return@modificar estado
            estado.copy(
                diaActual = indice,
                nombreDiaTexto = if (esNombreDeDiaPorDefecto(dia.nombre)) "" else dia.nombre,
            )
        }
    }

    /** El coach sale de la pantalla B: desde ahora se muestran los problemas del borrador. */
    fun cerrarDia() {
        modificar { it.copy(validacionVisible = true) }
    }

    /** Mueve el día [indice] una posición ([delta] -1 sube, +1 baja). `false` si no se pudo. */
    fun moverDia(indice: Int, delta: Int): Boolean {
        val dias = _uiState.value.borrador.dias
        val destino = indice + delta
        if (indice !in dias.indices || destino !in dias.indices) return false
        modificar { it.copy(borrador = BorradorRutina(dias.intercambiar(indice, destino))) }
        return true
    }

    /**
     * Quita el día [indice]. Si no tiene ejercicios se quita al instante y se ofrece "deshacer";
     * si tiene, queda pendiente de la confirmación del diálogo.
     */
    fun quitarDia(indice: Int) {
        val dia = _uiState.value.borrador.dias.getOrNull(indice) ?: return
        if (dia.ejercicios.isEmpty()) {
            quitarDiaYAvisar(indice)
        } else {
            modificar { it.copy(diaPorQuitar = indice) }
        }
    }

    fun confirmarQuitarDia() {
        val indice = _uiState.value.diaPorQuitar ?: return
        quitarDiaYAvisar(indice)
    }

    fun cancelarQuitarDia() {
        _uiState.update { it.copy(diaPorQuitar = null) }
    }

    /** Restaura el borrador anterior a la última baja, si no hubo otros cambios desde entonces. */
    fun deshacerQuitar() {
        val anterior = borradorAntesDeQuitar ?: return
        borradorAntesDeQuitar = null
        _uiState.update { it.copy(borrador = anterior) }
    }

    // ---- Pantalla B: día ----

    /** El coach tipea el nombre; vacío vuelve a "Día N". */
    fun onNombreDiaChange(texto: String) {
        modificar { estado ->
            val indice = estado.diaActual ?: return@modificar estado
            val dias = estado.borrador.dias
            if (indice !in dias.indices) return@modificar estado
            val tipeado = texto.take(MAXIMO_CARACTERES_NOMBRE_TIPEADO)
            val otros = dias.filterIndexed { i, _ -> i != indice }.map { it.nombre }
            val nombre = tipeado.trim().ifBlank { nombreDeDiaPorDefecto(otros) }
            estado.copy(
                nombreDiaTexto = tipeado,
                borrador = BorradorRutina(dias.reemplazar(indice, dias[indice].copy(nombre = nombre))),
            )
        }
    }

    fun moverEjercicio(indice: Int, delta: Int): Boolean {
        val estado = _uiState.value
        val diaIndice = estado.diaActual ?: return false
        val dia = estado.dia ?: return false
        val destino = indice + delta
        if (indice !in dia.ejercicios.indices || destino !in dia.ejercicios.indices) return false
        modificarDia(diaIndice) { it.copy(ejercicios = it.ejercicios.intercambiar(indice, destino)) }
        return true
    }

    fun quitarEjercicio(indice: Int) {
        val estado = _uiState.value
        val diaIndice = estado.diaActual ?: return
        val dia = estado.dia ?: return
        if (indice !in dia.ejercicios.indices) return
        val antes = estado.borrador
        modificarDia(diaIndice) { it.copy(ejercicios = it.ejercicios.filterIndexed { i, _ -> i != indice }) }
        borradorAntesDeQuitar = antes
        _eventos.trySend(RutinaEvento.EjercicioQuitado)
    }

    // ---- Pantalla D: parámetros ----

    /** Abre el formulario para el ejercicio recién elegido del catálogo. `false` si no se puede. */
    fun elegirEjercicio(ejercicio: Ejercicio): Boolean {
        val dia = _uiState.value.dia ?: return false
        val repetido = dia.ejercicios.any { it.ejercicio.id == ejercicio.id }
        if (repetido || !_uiState.value.puedeAgregarEjercicio) return false
        _uiState.update { it.copy(formulario = FormularioEjercicio.alta(ejercicio)) }
        return true
    }

    fun editarEjercicio(indice: Int) {
        val ejercicio = _uiState.value.dia?.ejercicios?.getOrNull(indice) ?: return
        _uiState.update { it.copy(formulario = FormularioEjercicio.edicion(indice, ejercicio)) }
    }

    fun onSeriesChange(valor: Int) = actualizarFormulario { it.conSeries(valor) }

    fun onRepeticionesChange(valor: Int) = actualizarFormulario { it.conRepeticiones(valor) }

    fun onDescansoChange(valor: Int) = actualizarFormulario { it.conDescanso(valor) }

    fun onCargaChange(texto: String) = actualizarFormulario { it.conCarga(texto) }

    fun onPideRirChange(valor: Boolean) = actualizarFormulario { it.conPideRir(valor) }

    /**
     * Pasa los parámetros del formulario al día: agrega el ejercicio al final, o reemplaza el que
     * se estaba editando. `false` si el formulario no es válido o ya no corresponde.
     */
    fun confirmarFormulario(): Boolean {
        val estado = _uiState.value
        val formulario = estado.formulario ?: return false
        val diaIndice = estado.diaActual ?: return false
        val dia = estado.dia ?: return false
        val ejercicio = formulario.aBorradorEjercicio() ?: return false
        val indiceEdicion = formulario.indiceEnEdicion
        val ejercicios = if (indiceEdicion != null) {
            if (indiceEdicion !in dia.ejercicios.indices) return false
            dia.ejercicios.reemplazar(indiceEdicion, ejercicio)
        } else {
            val repetido = dia.ejercicios.any { it.ejercicio.id == ejercicio.ejercicio.id }
            if (repetido || !estado.puedeAgregarEjercicio) return false
            dia.ejercicios + ejercicio
        }
        modificarDia(diaIndice) { it.copy(ejercicios = ejercicios) }
        _uiState.update { it.copy(formulario = null) }
        return true
    }

    // ---- Internos ----

    private fun actualizarFormulario(transformar: (FormularioEjercicio) -> FormularioEjercicio) {
        _uiState.update { estado -> estado.formulario?.let { estado.copy(formulario = transformar(it)) } ?: estado }
    }

    /** Aplica un cambio al estado e invalida el "deshacer" pendiente. */
    private inline fun modificar(transformar: (ConstructorRutinaUiState) -> ConstructorRutinaUiState) {
        borradorAntesDeQuitar = null
        _uiState.update { transformar(it) }
    }

    private fun modificarDia(indice: Int, transformar: (BorradorDia) -> BorradorDia) {
        modificar { estado ->
            val dias = estado.borrador.dias
            if (indice !in dias.indices) return@modificar estado
            estado.copy(borrador = BorradorRutina(dias.reemplazar(indice, transformar(dias[indice]))))
        }
    }

    private fun quitarDiaYAvisar(indice: Int) {
        val antes = _uiState.value.borrador
        modificar { estado ->
            estado.copy(
                borrador = BorradorRutina(estado.borrador.dias.filterIndexed { i, _ -> i != indice }),
                diaPorQuitar = null,
            )
        }
        borradorAntesDeQuitar = antes
        _eventos.trySend(RutinaEvento.DiaQuitado)
    }

    private companion object {
        /** Se deja tipear un poco más del máximo para poder mostrar el error de "muy largo". */
        const val MAXIMO_CARACTERES_NOMBRE_TIPEADO = LimitesRutina.NOMBRE_DIA_MAXIMO * 2
    }
}

private fun <T> List<T>.reemplazar(indice: Int, nuevo: T): List<T> =
    mapIndexed { i, actual -> if (i == indice) nuevo else actual }

private fun <T> List<T>.intercambiar(a: Int, b: Int): List<T> =
    toMutableList().also { lista ->
        val auxiliar = lista[a]
        lista[a] = lista[b]
        lista[b] = auxiliar
    }
