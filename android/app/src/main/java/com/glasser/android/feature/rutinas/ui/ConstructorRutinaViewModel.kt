package com.glasser.android.feature.rutinas.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.ErrorDeRutina
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import com.glasser.android.feature.rutinas.domain.RutinaRepository
import com.glasser.android.feature.rutinas.domain.aBorrador
import com.glasser.android.feature.rutinas.domain.validar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ViewModel del constructor de rutinas (pantallas A, B y D), compartido por todo el grafo del
 * constructor: el borrador sobrevive a la rotación y a los cambios de pantalla, y se descarta
 * cuando el coach sale del grafo. El borrador es puro estado en memoria. Al abrir se precarga con la
 * versión vigente (online, `docs/diseno/rutinas.md` 3.7) y [guardar] la manda como versión nueva.
 */
@HiltViewModel
class ConstructorRutinaViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
    private val rutinaRepository: RutinaRepository,
    private val ejercicioRepository: EjercicioRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConstructorRutinaUiState())
    val uiState: StateFlow<ConstructorRutinaUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<RutinaEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    private val _rutinaGuardada = Channel<Int>(Channel.BUFFERED)

    /** Emite el número de versión cada vez que la rutina se guarda: el coach vuelve al alumno. */
    val rutinaGuardada = _rutinaGuardada.receiveAsFlow()

    private var alumnoId: String? = null
    private var precargaJob: Job? = null

    /** Borrador de antes de la última baja, para "deshacer". Cualquier otro cambio lo invalida. */
    private var borradorAntesDeQuitar: BorradorRutina? = null

    /**
     * Muestra el nombre del alumno y precarga su rutina vigente. Idempotente por alumno: si el
     * constructor ya está abierto para [id] no vuelve a pedirla, así que no pisa lo que se armó.
     */
    fun iniciar(id: String) {
        if (alumnoId == id) return
        alumnoId = id
        viewModelScope.launch {
            alumnoRepository.alumno(id).collect { alumno ->
                _uiState.update { it.copy(nombreAlumno = alumno?.nombre) }
            }
        }
        precargar(id)
    }

    /** Vuelve a pedir la versión vigente después de un error de carga. */
    fun reintentarCarga() {
        val id = alumnoId ?: return
        if (_uiState.value.precarga !is PrecargaRutina.Error) return
        precargar(id)
    }

    /**
     * Guarda el borrador como versión nueva. Valida en local primero y no va al servidor si hay
     * problemas; ante cualquier error conserva el borrador. Ignora el toque si ya está guardando.
     */
    fun guardar() {
        val id = alumnoId ?: return
        val estado = _uiState.value
        if (!estado.puedeGuardar) return
        val aGuardar = estado.borradorResuelto
        if (aGuardar.validar().isNotEmpty()) {
            _uiState.update {
                it.copy(
                    validacionVisible = true,
                    guardado = EstadoDeGuardado.Inactivo,
                    diasConProblemaDelServidor = emptySet(),
                )
            }
            return
        }
        borradorAntesDeQuitar = null
        _uiState.update { it.copy(guardado = EstadoDeGuardado.Guardando, diasConProblemaDelServidor = emptySet()) }
        viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_GUARDADO_MS) { rutinaRepository.guardar(id, aGuardar) }
            val rutina = resultado?.getOrNull()
            if (rutina != null) {
                _uiState.update {
                    it.copy(
                        base = aGuardar,
                        versionVigente = rutina.version,
                        vigenteDesde = rutina.fechaInicio,
                        guardado = EstadoDeGuardado.Inactivo,
                    )
                }
                _rutinaGuardada.send(rutina.version)
            } else {
                registrarFalloDeGuardado(resultado?.exceptionOrNull(), aGuardar)
            }
        }
    }

    private fun precargar(id: String) {
        precargaJob?.cancel()
        _uiState.update { it.copy(precarga = PrecargaRutina.Cargando) }
        precargaJob = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_CARGA_MS) { cargarRutina(id) }
            _uiState.update { estado ->
                when (resultado) {
                    is Precargado.Con -> estado.precargadoCon(resultado.rutina, resultado.borrador)
                    Precargado.SinRutina -> estado.precargadoCon(null, BorradorRutina())
                    is Precargado.Fallo -> estado.copy(precarga = resultado.estado)
                    null -> estado.copy(precarga = PrecargaRutina.Error(sinConexion = false))
                }
            }
        }
    }

    /** Trae la versión vigente y la deja como borrador; el catálogo local se completa si falta algo. */
    private suspend fun cargarRutina(id: String): Precargado {
        rutinaRepository.cargar(id).onFailure { return Precargado.Fallo(it.comoPrecarga()) }
        val rutina = rutinaRepository.rutinaVigente(id).first() ?: return Precargado.SinRutina
        var borrador = rutina.aBorrador(catalogoLocal())
        if (borrador == null) {
            ejercicioRepository.sincronizar().onFailure { return Precargado.Fallo(it.comoPrecarga()) }
            borrador = rutina.aBorrador(catalogoLocal())
        }
        return borrador?.let { Precargado.Con(rutina, it) }
            ?: Precargado.Fallo(PrecargaRutina.Error(sinConexion = false))
    }

    private suspend fun catalogoLocal(): Map<String, Ejercicio> =
        ejercicioRepository.buscar("", null).first().associateBy { it.id }

    private fun ConstructorRutinaUiState.precargadoCon(
        rutina: Rutina?,
        borrador: BorradorRutina,
    ): ConstructorRutinaUiState {
        val inicial = borrador.conNombresPorPosicion()
        return copy(
            precarga = PrecargaRutina.Lista,
            borrador = inicial,
            base = inicial.conNombresResueltos(),
            versionVigente = rutina?.version,
            vigenteDesde = rutina?.fechaInicio,
            guardado = EstadoDeGuardado.Inactivo,
        )
    }

    private fun registrarFalloDeGuardado(causa: Throwable?, enviado: BorradorRutina) {
        val error = when (causa) {
            is ErrorDeRutina.SinConexion -> ErrorDeGuardado.SinConexion
            is ErrorDeRutina.AlumnoNoEncontrado -> ErrorDeGuardado.AlumnoNoDisponible
            is ErrorDeRutina.ConflictoDeConcurrencia -> ErrorDeGuardado.Conflicto
            is ErrorDeRutina.Validacion -> ErrorDeGuardado.Validacion(causa.mensaje, causa.detalles)
            else -> ErrorDeGuardado.Generico
        }
        val marcados = (error as? ErrorDeGuardado.Validacion)
            ?.detalles?.mapNotNull { it.dia }?.filter { it in enviado.dias.indices }?.toSet().orEmpty()
        _uiState.update { it.copy(guardado = EstadoDeGuardado.Fallo(error), diasConProblemaDelServidor = marcados) }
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
        modificar {
            it.copy(
                borrador = BorradorRutina(dias.intercambiar(indice, destino)),
                diasConProblemaDelServidor = it.diasConProblemaDelServidor.map { marca ->
                    when (marca) {
                        indice -> destino
                        destino -> indice
                        else -> marca
                    }
                }.toSet(),
            )
        }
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
        _uiState.update { it.copy(borrador = anterior, diasConProblemaDelServidor = emptySet()) }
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
                diasConProblemaDelServidor = estado.diasConProblemaDelServidor - indice,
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
            estado.copy(
                borrador = BorradorRutina(dias.reemplazar(indice, transformar(dias[indice]))),
                diasConProblemaDelServidor = estado.diasConProblemaDelServidor - indice,
            )
        }
    }

    private fun quitarDiaYAvisar(indice: Int) {
        val antes = _uiState.value.borrador
        modificar { estado ->
            estado.copy(
                borrador = BorradorRutina(estado.borrador.dias.filterIndexed { i, _ -> i != indice }),
                diaPorQuitar = null,
                diasConProblemaDelServidor = emptySet(),
            )
        }
        borradorAntesDeQuitar = antes
        _eventos.trySend(RutinaEvento.DiaQuitado)
    }

    private sealed interface Precargado {
        data class Con(val rutina: Rutina, val borrador: BorradorRutina) : Precargado
        data object SinRutina : Precargado
        data class Fallo(val estado: PrecargaRutina) : Precargado
    }

    private companion object {
        const val TIEMPO_MAXIMO_CARGA_MS = 10_000L
        const val TIEMPO_MAXIMO_GUARDADO_MS = 15_000L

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

private fun Throwable.comoPrecarga(): PrecargaRutina = when (this) {
    is ErrorDeRutina.AlumnoNoEncontrado -> PrecargaRutina.AlumnoNoDisponible
    is ErrorDeRutina.SinConexion -> PrecargaRutina.Error(sinConexion = true)
    else -> PrecargaRutina.Error(sinConexion = false)
}

/** Un nombre precargado que es "Día {posición}" (sin distinguir mayúsculas) pasa a ser "sin nombre". */
private fun BorradorRutina.conNombresPorPosicion(): BorradorRutina = BorradorRutina(
    dias.mapIndexed { indice, dia ->
        val porDefecto = "Día ${indice + 1}"
        if (dia.nombre.trim().equals(porDefecto, ignoreCase = true)) dia.copy(nombre = porDefecto) else dia
    },
)
