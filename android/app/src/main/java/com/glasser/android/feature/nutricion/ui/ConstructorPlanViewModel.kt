package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.feature.nutricion.domain.LimitesPlan
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoach
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Lo más que se espera a la versión vigente (spec 4.5). */
internal const val TIEMPO_MAXIMO_CARGA_DEL_PLAN_MS = 10_000L

/** Lo más que se espera al guardar (spec 4.5). */
internal const val TIEMPO_MAXIMO_GUARDADO_DEL_PLAN_MS = 15_000L

/**
 * ViewModel del constructor del plan de alimentación (pantallas A, B, C y D y hoja E), compartido por todo el grafo del
 * constructor: el borrador sobrevive a la rotación y a los cambios de pantalla, y se descarta al salir del grafo.
 * Es puro estado en memoria (spec 0.2). Al abrir pide la versión vigente (nunca abre en blanco ante un error) y
 * [guardar] la manda como versión nueva. Los límites y reglas salen de [BorradorPlan]: acá solo se coordina.
 */
@HiltViewModel
class ConstructorPlanViewModel @Inject constructor(
    private val alumnoRepository: AlumnoRepository,
    private val planRepository: PlanAlimentacionCoachRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConstructorPlanUiState())
    val uiState: StateFlow<ConstructorPlanUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<PlanEvento>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    private val _planGuardado = Channel<Int>(Channel.BUFFERED)

    /** Emite el número de versión cada vez que el plan se guarda: la pantalla pasa a la confirmación. */
    val planGuardado = _planGuardado.receiveAsFlow()

    private var alumnoId: String? = null
    private var cargaJob: Job? = null

    /** Borrador de antes de la última baja o copia, para "Deshacer". Cualquier otro cambio lo invalida. */
    private var borradorParaDeshacer: BorradorPlan? = null

    /**
     * Muestra el nombre del alumno y precarga su plan vigente. Idempotente por alumno: si el constructor ya está
     * abierto para [id] no vuelve a pedirlo, así que no pisa lo que se armó.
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
        if (_uiState.value.precarga !is PrecargaPlan.Error) return
        _uiState.update { it.copy(precarga = PrecargaPlan.Cargando) }
        precargar(id)
    }

    /**
     * "Recargar" tras un conflicto (409): reemplaza el borrador por la versión vigente del servidor (spec 10). Si no se
     * puede pedir, el borrador se conserva y se avisa.
     */
    fun recargar() {
        val id = alumnoId ?: return
        val estado = _uiState.value
        if (!estado.conflicto || estado.recargando) return
        _uiState.update { it.copy(recargando = true, errorDeRecarga = false) }
        cargaJob?.cancel()
        cargaJob = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_CARGA_DEL_PLAN_MS) { planRepository.vigente(id) }
            val falla = resultado?.exceptionOrNull()
            borradorParaDeshacer = null
            _uiState.update { actual ->
                when {
                    resultado?.isSuccess == true -> actual.precargadoCon(resultado.getOrNull())
                    falla is ErrorDePlanCoach.AlumnoNoDisponible -> actual.sinAlumno()
                    else -> actual.copy(recargando = false, errorDeRecarga = true)
                }
            }
        }
    }

    /**
     * Guarda el borrador como versión nueva. Ignora el toque si no se puede guardar o si ya está guardando (un doble toque
     * no manda dos veces); ante cualquier error conserva el borrador, salvo el 404.
     */
    fun guardar() {
        val id = alumnoId ?: return
        val estado = _uiState.value
        if (!estado.puedeGuardar) return
        val aGuardar = estado.borrador
        borradorParaDeshacer = null
        _uiState.update { it.copy(guardado = EstadoDeGuardadoPlan.Guardando, marcasDelServidor = emptyMap()) }
        viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_GUARDADO_DEL_PLAN_MS) { planRepository.guardar(id, aGuardar) }
            val plan = resultado?.getOrNull()
            if (plan != null) {
                _uiState.update {
                    it.precargadoCon(plan).copy(
                        resumenGuardado = ResumenDePlanGuardado(plan.version, plan.dias.size, plan.dias.sumOf { dia -> dia.comidas.size }),
                    )
                }
                _planGuardado.send(plan.version)
            } else {
                registrarFalloDeGuardado(resultado?.exceptionOrNull(), aGuardar)
            }
        }
    }

    private fun precargar(id: String) {
        cargaJob?.cancel()
        cargaJob = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_CARGA_DEL_PLAN_MS) { planRepository.vigente(id) }
            _uiState.update { estado ->
                when {
                    resultado?.isSuccess == true -> estado.precargadoCon(resultado.getOrNull())
                    resultado?.exceptionOrNull() is ErrorDePlanCoach.AlumnoNoDisponible -> estado.sinAlumno()
                    else -> estado.copy(
                        precarga = PrecargaPlan.Error(sinConexion = resultado?.exceptionOrNull() is ErrorDePlanCoach.SinConexion),
                    )
                }
            }
        }
    }

    private fun ConstructorPlanUiState.precargadoCon(plan: PlanAlimentacionCoach?): ConstructorPlanUiState = copy(
        precarga = PrecargaPlan.Lista,
        borrador = BorradorPlan.desde(plan),
        versionVigente = plan?.version,
        vigenteDesde = plan?.fechaInicio,
        diaActual = null,
        comidaActual = null,
        comidaEnNombre = null,
        nombreTocado = false,
        formulario = null,
        selectorDeDia = null,
        diaPorQuitar = null,
        comidaPorQuitar = null,
        guardado = EstadoDeGuardadoPlan.Inactivo,
        conflicto = false,
        recargando = false,
        errorDeRecarga = false,
        marcasDelServidor = emptyMap(),
        resumenGuardado = null,
    )

    /** El 404 pierde el borrador: no hay a dónde guardarlo (spec 10). */
    private fun ConstructorPlanUiState.sinAlumno(): ConstructorPlanUiState = precargadoCon(null).copy(
        precarga = PrecargaPlan.AlumnoNoDisponible,
    )

    private fun registrarFalloDeGuardado(causa: Throwable?, enviado: BorradorPlan) {
        _uiState.update { estado ->
            when (causa) {
                is ErrorDePlanCoach.AlumnoNoDisponible -> estado.sinAlumno()
                is ErrorDePlanCoach.ConflictoDeConcurrencia -> estado.copy(guardado = EstadoDeGuardadoPlan.Inactivo, conflicto = true)
                is ErrorDePlanCoach.Validacion -> estado.copy(
                    guardado = EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.Validacion(causa.mensaje, causa.detalles)),
                    marcasDelServidor = causa.marcasEn(enviado),
                )
                is ErrorDePlanCoach.SinConexion -> estado.copy(guardado = EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.SinConexion))
                else -> estado.copy(guardado = EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.Generico))
            }
        }
    }

    /** Cada día que el servidor marcó, con las comidas marcadas que existen en lo que se mandó. */
    private fun ErrorDePlanCoach.Validacion.marcasEn(borrador: BorradorPlan): Map<DiaDeLaSemana, Set<Long>> {
        val marcas = mutableMapOf<DiaDeLaSemana, Set<Long>>()
        detalles.forEach { detalle ->
            val dia = detalle.dia?.let(borrador::dia) ?: return@forEach
            val comida = detalle.comida?.takeIf { clave -> dia.comidas.any { it.clave == clave } }
            marcas[dia.dia] = marcas[dia.dia].orEmpty() + listOfNotNull(comida)
        }
        return marcas
    }

    // ---- Pantalla A: días ----

    fun abrirSelectorParaAgregarDia() {
        if (!_uiState.value.puedeAgregarDia || _uiState.value.guardando) return
        _uiState.update { it.copy(selectorDeDia = SelectorDeDia.Agregar) }
    }

    fun abrirSelectorParaCopiar(origen: DiaDeLaSemana) {
        val estado = _uiState.value
        if (estado.guardando || estado.borrador.dia(origen) == null) return
        _uiState.update { it.copy(selectorDeDia = SelectorDeDia.Copiar(origen)) }
    }

    fun cerrarSelectorDeDia() {
        _uiState.update { it.copy(selectorDeDia = null) }
    }

    /** Agrega [dia] vacío y lo deja abierto. `false` si ya estaba o si el plan ya tiene 7 días. */
    fun agregarDia(dia: DiaDeLaSemana): Boolean {
        val estado = _uiState.value
        if (estado.guardando || dia !in estado.diasLibres || !estado.puedeAgregarDia) return false
        modificar(dia) { it.agregarDia(dia) }
        _uiState.update { it.copy(diaActual = dia, comidaActual = null, selectorDeDia = null) }
        return true
    }

    /**
     * Suma o saca [destino] de los días a los que se copia; el día de origen nunca es destino. Los destinos nuevos no
     * pueden pasar de 7 días en total: solo hay 7 días de la semana y cada uno aparece una vez.
     */
    fun alternarDestinoDeCopia(destino: DiaDeLaSemana) {
        _uiState.update { estado ->
            val selector = estado.selectorDeDia as? SelectorDeDia.Copiar ?: return@update estado
            if (destino == selector.origen) return@update estado
            val elegidos = if (destino in selector.elegidos) selector.elegidos - destino else selector.elegidos + destino
            estado.copy(selectorDeDia = selector.copy(elegidos = elegidos))
        }
    }

    /** Copia el día de origen a los elegidos y ofrece "Deshacer" (spec 4.7). */
    fun confirmarCopia() {
        val estado = _uiState.value
        val selector = estado.selectorDeDia as? SelectorDeDia.Copiar ?: return
        if (selector.elegidos.isEmpty() || estado.guardando) return
        val copiado = estado.borrador.copiarDia(selector.origen, selector.elegidos)
        if (copiado == estado.borrador) return
        modificar { copiado }
        borradorParaDeshacer = estado.borrador
        _uiState.update { it.copy(selectorDeDia = null) }
        _eventos.trySend(PlanEvento.DiaCopiado(selector.origen, selector.elegidos.size))
    }

    fun abrirDia(dia: DiaDeLaSemana) {
        if (_uiState.value.borrador.dia(dia) == null) return
        _uiState.update { it.copy(diaActual = dia, comidaActual = null, comidaEnNombre = null, nombreTocado = false) }
    }

    /**
     * Quita [dia]. Sin comidas se quita al instante y se ofrece "Deshacer"; con comidas queda pendiente del diálogo.
     */
    fun quitarDia(dia: DiaDeLaSemana) {
        val estado = _uiState.value
        val actual = estado.borrador.dia(dia) ?: return
        if (estado.guardando) return
        if (actual.comidas.isEmpty()) quitarDiaYAvisar(dia) else _uiState.update { it.copy(diaPorQuitar = dia) }
    }

    fun confirmarQuitarDia() {
        val dia = _uiState.value.diaPorQuitar ?: return
        quitarDiaYAvisar(dia)
    }

    fun cancelarQuitarDia() {
        _uiState.update { it.copy(diaPorQuitar = null) }
    }

    /** Restaura el borrador anterior a la última baja o copia, si no hubo otros cambios desde entonces. */
    fun deshacer() {
        val anterior = borradorParaDeshacer ?: return
        borradorParaDeshacer = null
        _uiState.update { it.copy(borrador = anterior, marcasDelServidor = emptyMap()) }
    }

    private fun quitarDiaYAvisar(dia: DiaDeLaSemana) {
        val antes = _uiState.value.borrador
        modificar { it.quitarDia(dia) }
        borradorParaDeshacer = antes
        _uiState.update { it.copy(diaPorQuitar = null) }
        _eventos.trySend(PlanEvento.DiaQuitado(dia))
    }

    // ---- Pantalla B: comidas del día ----

    /**
     * Agrega una comida sin nombre al día abierto y deja su nombre en edición (spec 5.6). Devuelve su clave, o `null`
     * si el día ya tiene 8 comidas.
     */
    fun agregarComida(): Long? {
        val estado = _uiState.value
        val dia = estado.diaActual ?: return null
        if (estado.guardando || !estado.puedeAgregarComida) return null
        val clave = estado.borrador.proximaClave
        modificar(dia) { it.agregarComida(dia) }
        _uiState.update { it.copy(comidaEnNombre = clave, nombreTocado = false, comidaRecienCreada = clave) }
        return clave
    }

    /** El lápiz de la comida: edita solo el nombre (frame 10). */
    fun editarNombre(clave: Long) {
        if (_uiState.value.comidaEnNombre == clave || _uiState.value.dia?.comidas?.any { it.clave == clave } != true) return
        _uiState.update { it.copy(comidaEnNombre = clave, nombreTocado = false, comidaRecienCreada = null) }
    }

    fun onNombreChange(texto: String) {
        val estado = _uiState.value
        val dia = estado.diaActual ?: return
        val clave = estado.comidaEnNombre ?: return
        modificar(dia) { it.renombrarComida(dia, clave, texto.take(LimitesPlan.NOMBRE_COMIDA_MAX)) }
        _uiState.update { it.copy(nombreTocado = true) }
    }

    /** Se confirmó el nombre (`Done`) o el campo perdió el foco. */
    fun terminarNombre() {
        _uiState.update { it.copy(comidaEnNombre = null, nombreTocado = false, comidaRecienCreada = null) }
    }

    /**
     * `Done` en el nombre. Si la comida es recién creada y ya tiene nombre, abre sus alimentos (ahorra un toque) y devuelve
     * `true`: la pantalla navega. Con una comida que ya existía, o sin nombre, solo termina la edición.
     */
    fun confirmarNombre(): Boolean {
        val estado = _uiState.value
        val clave = estado.comidaEnNombre ?: return false
        val abrir = clave == estado.comidaRecienCreada &&
            estado.dia?.comidas?.firstOrNull { it.clave == clave }?.nombreLimpio?.isNotEmpty() == true
        terminarNombre()
        if (abrir) abrirComida(clave)
        return abrir
    }

    /**
     * Mueve la comida [clave] una posición ([delta] -1 sube, +1 baja). Devuelve la posición nueva (desde 1) o `null`
     * si ya está en el extremo.
     */
    fun moverComida(clave: Long, delta: Int): Int? {
        val estado = _uiState.value
        val dia = estado.dia ?: return null
        if (estado.guardando) return null
        val actual = dia.comidas.indexOfFirst { it.clave == clave }
        val destino = actual + delta
        if (actual < 0 || destino !in dia.comidas.indices) return null
        modificar(dia.dia) { it.moverComida(dia.dia, clave, destino) }
        return destino + 1
    }

    /** Pide confirmar la baja de la comida [clave] (frame 12). */
    fun quitarComida(clave: Long) {
        val estado = _uiState.value
        if (estado.guardando || estado.dia?.comidas?.any { it.clave == clave } != true) return
        _uiState.update { it.copy(comidaPorQuitar = clave) }
    }

    fun confirmarQuitarComida() {
        val estado = _uiState.value
        val clave = estado.comidaPorQuitar ?: return
        val dia = estado.dia ?: return
        val comida = dia.comidas.firstOrNull { it.clave == clave } ?: return
        modificar(dia.dia) { it.quitarComida(dia.dia, clave) }
        borradorParaDeshacer = estado.borrador
        _uiState.update { it.copy(comidaPorQuitar = null, comidaEnNombre = it.comidaEnNombre.takeIf { en -> en != clave }) }
        _eventos.trySend(PlanEvento.ComidaQuitada(comida.nombreLimpio))
    }

    fun cancelarQuitarComida() {
        _uiState.update { it.copy(comidaPorQuitar = null) }
    }

    /** Abre la pantalla "Alimentos de la comida" (frame 19). */
    fun abrirComida(clave: Long) {
        if (_uiState.value.dia?.comidas?.any { it.clave == clave } != true) return
        _uiState.update { it.copy(comidaActual = clave, comidaEnNombre = null, nombreTocado = false) }
    }

    // ---- Pantallas C y D y hoja E: alimentos ----

    /**
     * Abre la hoja de parámetros para el [alimento] recién elegido del selector. `false` si no se puede: la comida ya
     * tiene 20 alimentos, o ya está ese alimento (se avisa y no se agrega, spec 8.1), o no tiene porciones.
     */
    fun elegirAlimento(alimento: Alimento): Boolean {
        val estado = _uiState.value
        val comida = estado.comida ?: return false
        if (estado.guardando || !estado.puedeAgregarAlimento) return false
        if (comida.alimentos.any { it.alimentoId == alimento.id }) {
            _eventos.trySend(PlanEvento.AlimentoRepetido(alimento.nombre))
            return false
        }
        val formulario = FormularioAlimento.alta(alimento) ?: return false
        _uiState.update { it.copy(formulario = formulario) }
        return true
    }

    /** Abre la hoja de parámetros con el alimento [clave] de la comida abierta, para editarlo o quitarlo. */
    fun editarAlimento(clave: Long) {
        val alimento = _uiState.value.comida?.alimentos?.firstOrNull { it.clave == clave } ?: return
        _uiState.update { it.copy(formulario = FormularioAlimento.edicion(alimento)) }
    }

    fun cerrarFormulario() {
        _uiState.update { it.copy(formulario = null) }
    }

    fun onPorcionElegida(porcionId: String) = actualizarFormulario { formulario ->
        if (formulario.porciones.none { it.id == porcionId }) formulario else formulario.copy(porcionId = porcionId, eligiendoPorcion = false)
    }

    fun alternarEleccionDePorcion() = actualizarFormulario { it.copy(eligiendoPorcion = !it.eligiendoPorcion) }

    fun onCantidadChange(texto: String) = actualizarFormulario { it.copy(cantidadTexto = texto.take(LARGO_MAXIMO_DE_LA_CANTIDAD)) }

    /** Un paso de los botones − y +: el valor nuevo en porciones, con 2 decimales. */
    fun onCantidadPaso(valor: Double) = actualizarFormulario { it.copy(cantidadTexto = formatearCentesimas((valor * 100).roundToLong())) }

    /**
     * Pasa los parámetros de la hoja al borrador: agrega el alimento al final de la comida, o cambia el que se estaba
     * editando. `false` si la hoja no es válida o ya no corresponde.
     */
    fun confirmarFormulario(): Boolean {
        val estado = _uiState.value
        val formulario = estado.formulario ?: return false
        val dia = estado.diaActual ?: return false
        val comida = estado.comida ?: return false
        val cantidad = formulario.cantidadCentesimas ?: return false
        val porcion = formulario.porcion ?: return false
        if (estado.guardando) return false
        val edicion = formulario.claveEnEdicion
        val nuevo = if (edicion != null) {
            if (comida.alimentos.none { it.clave == edicion }) return false
            estado.borrador.editarAlimento(dia, comida.clave, edicion, cantidad, porcion.id)
        } else {
            val alimento = formulario.alimento ?: return false
            if (!estado.puedeAgregarAlimento || comida.alimentos.any { it.alimentoId == alimento.id }) return false
            estado.borrador.agregarAlimento(dia, comida.clave, alimento, porcion, cantidad)
        }
        modificar { nuevo }
        _uiState.update { it.copy(formulario = null) }
        return true
    }

    /** "Quitar alimento" de la hoja de edición: lo saca de la comida y ofrece "Deshacer". */
    fun quitarAlimentoEnEdicion() {
        val estado = _uiState.value
        val clave = estado.formulario?.claveEnEdicion ?: return
        val dia = estado.diaActual ?: return
        val comida = estado.comida ?: return
        if (estado.guardando) return
        modificar(dia) { it.quitarAlimento(dia, comida.clave, clave) }
        borradorParaDeshacer = estado.borrador
        _uiState.update { it.copy(formulario = null) }
        _eventos.trySend(PlanEvento.AlimentoQuitado)
    }

    // ---- Internos ----

    private fun actualizarFormulario(transformar: (FormularioAlimento) -> FormularioAlimento) {
        _uiState.update { estado -> estado.formulario?.let { estado.copy(formulario = transformar(it)) } ?: estado }
    }

    /**
     * Aplica un cambio al borrador e invalida el "Deshacer" pendiente. Lo que el servidor marcó en [dia] (o en todo el plan
     * si es `null`) deja de marcarse: el coach lo está corrigiendo.
     */
    private inline fun modificar(dia: DiaDeLaSemana? = null, transformar: (BorradorPlan) -> BorradorPlan) {
        borradorParaDeshacer = null
        _uiState.update { estado ->
            estado.copy(
                borrador = transformar(estado.borrador),
                marcasDelServidor = if (dia == null) emptyMap() else estado.marcasDelServidor - dia,
            )
        }
    }
}
