package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.entrenamiento.ui.TOPE_DE_DESCARGA_MS
import com.glasser.android.feature.nutricion.domain.ComparativoDelDia
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDePlanAlimentacion
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionAlumnoRepository
import com.glasser.android.feature.nutricion.domain.PlanDelDia
import com.glasser.android.feature.nutricion.domain.RegistroComidaRepository
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Avisos de una sola vez de Nutrición. */
sealed interface EventoDeNutricion {

    /** Se registró la comida [nombre]: se ofrece "Deshacer" durante la ventana (spec 3.6). */
    data class ComidaRegistrada(val registroId: String, val nombre: String) : EventoDeNutricion

    /** No se pudo escribir el registro (error local, raro). */
    data object NoSePudoRegistrar : EventoDeNutricion

    /** Se deshizo el registro de la comida [nombre]. */
    data class ComidaDeshecha(val nombre: String) : EventoDeNutricion

    /** Ya pasó la ventana o la comida ya salió del celular: no se borró nada. */
    data object NoSePuedeDeshacer : EventoDeNutricion

    /** "Volver a revisar" o "Reintentar" falló por falta de conexión. */
    data object SinConexionAlRevisar : EventoDeNutricion
}

/**
 * ViewModel de Nutrición y de la tarjeta "Tus comidas de hoy" de Hoy, que lo comparten (se crea una sola vez por
 * grafo del alumno). El plan y los registros se leen siempre de Room y la red solo refresca el plan: al crearse
 * llama a [PlanAlimentacionAlumnoRepository.sincronizar] con el mismo tope de 10 s que la rutina, y nada de lo que
 * registra el alumno espera a la red (regla 2).
 *
 * "Hoy" es la fecha local del celular y se vuelve a calcular en [onPantallaVisible]. "Comí lo asignado" registra la
 * modalidad PLAN_COMPLETO con un toque, sin diálogo: la reversibilidad la da "Deshacer" ([onDeshacer]), que vale lo
 * que la ventana de la cola. " · Sin enviar" sale de [marcaDeEnvioDeComida] con la hora de [reloj], y el estado se
 * vuelve a armar justo cuando alguna comida pendiente la cumple.
 */
@HiltViewModel
class NutricionViewModel @Inject constructor(
    private val planRepository: PlanAlimentacionAlumnoRepository,
    private val registroRepository: RegistroComidaRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    private val fecha = MutableStateFlow(hoy())
    private val sincronizacion = MutableStateFlow(Sincronizacion())
    private val registrando = MutableStateFlow<Set<String>>(emptySet())
    private var trabajoDeSincronizacion: Job? = null

    private val _eventos = Channel<EventoDeNutricion>(Channel.BUFFERED)

    /** Avisos de una sola vez: registrar, deshacer y la falta de conexión al revisar. */
    val eventos: Flow<EventoDeNutricion> = _eventos.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val datos: Flow<Datos> = fecha.flatMapLatest { dia ->
        combine(
            planRepository.observarDia(DiaDeLaSemana.de(dia)),
            registrosConLaHora(dia),
            registroRepository.observarComparativo(dia),
        ) { plan, (registros, ahora), comparativo -> Datos(dia, plan, registros, ahora, comparativo) }
    }

    val uiState: StateFlow<NutricionUiState> = combine(
        datos,
        registrando,
        sincronizacion,
        registroRepository.observarRechazadas(),
    ) { datos, enCurso, sync, rechazadas ->
        NutricionUiState(
            plan = estadoDelPlan(datos, enCurso, sync),
            comidasRechazadas = rechazadas,
            revisando = sync.enCurso && sync.resultado != null,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NutricionUiState())

    init {
        sincronizar(avisarSiNoHayConexion = false)
    }

    /** "Volver a revisar" y "Reintentar". */
    fun onReintentar() = sincronizar(avisarSiNoHayConexion = true)

    /** Se volvió a mostrar la pantalla: si cambió el día, se reconstruye (spec 0.6). */
    fun onPantallaVisible() {
        fecha.value = hoy()
    }

    /**
     * "Comí lo asignado" en la comida [comidaId]: la registra como lo asignado y avisa por [eventos] para ofrecer
     * "Deshacer". Ignora un segundo toque mientras se escribe y mientras la comida está registrada.
     */
    fun onComiLoAsignado(comidaId: String) {
        val comida = comidas().firstOrNull { it.id == comidaId } ?: return
        if (comida.estado !is EstadoDeComida.Pendiente) return
        // Se marca antes de lanzar: un segundo toque en el mismo cuadro ya la encuentra "registrando".
        if (comidaId in registrando.value) return
        registrando.update { it + comidaId }
        viewModelScope.launch {
            registroRepository.registrar(
                comidaPlanificadaId = comidaId,
                fecha = fecha.value,
                modalidad = ModalidadDeComida.PLAN_COMPLETO,
                alimentos = null,
                descripcion = null,
            ).fold(
                // Sigue "registrando" hasta que Room la muestre registrada: así la tarjeta no parpadea.
                onSuccess = { registroId -> _eventos.send(EventoDeNutricion.ComidaRegistrada(registroId, comida.nombre)) },
                onFailure = {
                    registrando.update { it - comidaId }
                    _eventos.send(EventoDeNutricion.NoSePudoRegistrar)
                },
            )
        }
    }

    /** Registrar comida guardó el registro [registroId] de la comida [nombre]: se ofrece deshacerlo. */
    fun onComidaGuardada(registroId: String, nombre: String) {
        _eventos.trySend(EventoDeNutricion.ComidaRegistrada(registroId, nombre))
    }

    /** "Deshacer": borra el registro [registroId] si todavía está dentro de la ventana. */
    fun onDeshacer(registroId: String) {
        val comida = comidas().firstOrNull { (it.estado as? EstadoDeComida.Registrada)?.registro?.id == registroId }
        viewModelScope.launch {
            registroRepository.deshacer(registroId).fold(
                onSuccess = {
                    comida?.let { deshecha -> registrando.update { it - deshecha.id } }
                    _eventos.send(EventoDeNutricion.ComidaDeshecha(comida?.nombre.orEmpty()))
                },
                onFailure = { _eventos.send(EventoDeNutricion.NoSePuedeDeshacer) },
            )
        }
    }

    private fun comidas(): List<ComidaDelDia> = (uiState.value.plan as? EstadoDelPlan.ConComidas)?.comidas.orEmpty()

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()

    private fun sincronizar(avisarSiNoHayConexion: Boolean) {
        if (trabajoDeSincronizacion?.isActive == true) return
        sincronizacion.update { it.copy(enCurso = true) }
        trabajoDeSincronizacion = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { planRepository.sincronizar() }
                ?.fold(
                    onSuccess = { Resultado.EXITOSA },
                    onFailure = { error ->
                        if (error is ErrorDePlanAlimentacion.SinConexion) Resultado.SIN_CONEXION else Resultado.ERROR
                    },
                )
                ?: Resultado.ERROR
            sincronizacion.update {
                Sincronizacion(
                    enCurso = false,
                    resultado = resultado,
                    exitosaAlgunaVez = it.exitosaAlgunaVez || resultado == Resultado.EXITOSA,
                )
            }
            if (avisarSiNoHayConexion && resultado == Resultado.SIN_CONEXION) {
                _eventos.send(EventoDeNutricion.SinConexionAlRevisar)
            }
        }
    }

    /**
     * Los registros de [dia] con la hora en que se armaron. Se vuelve a emitir justo cuando alguna comida
     * pendiente pasa a mostrar " · Sin enviar", sin consultar el reloj cada segundo.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun registrosConLaHora(dia: LocalDate): Flow<Pair<List<RegistroDeComida>, Instant>> =
        registroRepository.observarRegistros(dia).flatMapLatest { registros ->
            flow {
                while (true) {
                    val ahora = reloj()
                    emit(registros to ahora)
                    val espera = tiempoHastaLaProximaMarcaDeComida(registros, ahora) ?: break
                    delay(espera.toMillis().coerceAtLeast(1))
                }
            }
        }

    private fun estadoDelPlan(datos: Datos, enCurso: Set<String>, sync: Sincronizacion): EstadoDelPlan {
        val plan = datos.plan
        val dia = plan?.dia
        return when {
            plan == null -> when {
                sync.resultado == null -> EstadoDelPlan.Cargando
                // El servidor ya dijo que no hay plan: un intento sin conexión después no lo desmiente.
                sync.exitosaAlgunaVez && sync.resultado != Resultado.ERROR -> EstadoDelPlan.SinPlan
                sync.resultado == Resultado.SIN_CONEXION -> EstadoDelPlan.NuncaDescargadaSinConexion
                else -> EstadoDelPlan.ErrorDeDescarga
            }
            dia == null || dia.comidas.isEmpty() -> EstadoDelPlan.DiaSinComidas
            else -> EstadoDelPlan.ConComidas(
                fecha = datos.fecha,
                comparativa = datos.comparativo.conAsignado(dia.totales),
                comidas = armarComidas(dia, datos.registros, datos.ahora, enCurso),
            )
        }
    }

    private data class Datos(
        val fecha: LocalDate,
        val plan: PlanDelDia?,
        val registros: List<RegistroDeComida>,
        val ahora: Instant,
        val comparativo: ComparativoDelDia,
    )

    private enum class Resultado { EXITOSA, SIN_CONEXION, ERROR }

    /**
     * @property resultado resultado del último intento terminado, `null` si todavía no terminó ninguno.
     * @property exitosaAlgunaVez algún intento terminó bien: sabemos qué dice el servidor del plan.
     */
    private data class Sincronizacion(
        val enCurso: Boolean = true,
        val resultado: Resultado? = null,
        val exitosaAlgunaVez: Boolean = false,
    )
}
