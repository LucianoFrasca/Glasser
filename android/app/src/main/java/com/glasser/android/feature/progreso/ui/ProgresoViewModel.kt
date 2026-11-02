package com.glasser.android.feature.progreso.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.entrenamiento.ui.ANTIRREBOTE_SIN_ENVIAR
import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lo más que se muestra el esqueleto de la primera carga sin que la red responda (progreso.md 6.1). */
internal val TOPE_DEL_ESQUELETO: Duration = Duration.ofSeconds(10)

/**
 * ViewModel de la pantalla Progreso. El peso y las fotos se leen siempre de [ProgresoRepository] (que lee de Room):
 * pintan al instante y nunca esperan a la red. Al abrirse y cada vez que la pantalla vuelve a verse pide un refresco sin
 * bloquear nada; si no hay red, la pantalla lo dice en la fila de sincronización y sigue mostrando lo local. Borrar un
 * peso necesita red (D-132): sin ella no se cambia nada y se avisa.
 *
 * "Sin enviar" espera [ANTIRREBOTE_SIN_ENVIAR] desde que el peso o la foto se ve pendiente (una foto cuenta desde que se
 * guardó), así con señal no parpadea (D-148). El consentimiento sale de la marca local y, si el backend responde que falta
 * (`SinConsentimiento`), de ese rechazo (D-146).
 */
@HiltViewModel
class ProgresoViewModel @Inject constructor(
    private val repositorio: ProgresoRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    private val fecha = MutableStateFlow(hoy())
    private val ahora = MutableStateFlow(reloj())
    private val local = MutableStateFlow(Local())
    private val intentoDeLectura = MutableStateFlow(0)
    private val pendienteDesde = mutableMapOf<String, Instant>()
    private var refresco: Job? = null
    private var borrado: Job? = null
    private var ultimaVezMostrada = false

    private val _eventos = Channel<EventoDeProgreso>(Channel.BUFFERED)

    /** Avisos de una sola vez: el borrado salió bien o no. */
    val eventos: Flow<EventoDeProgreso> = _eventos.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lectura: Flow<Lectura> = intentoDeLectura.flatMapLatest {
        combine(repositorio.observarPeso(), repositorio.observarFotos(), repositorio.observarConsentimiento()) { peso, fotos, aceptado ->
            Lectura.Datos(peso, fotos, aceptado) as Lectura
        }
            // Un fallo de Room no tumba la pantalla: se ofrece "Reintentar".
            .catch { emit(Lectura.Error) }
    }

    val uiState: StateFlow<ProgresoUiState> = combine(lectura, fecha, local, ahora) { lectura, hoy, local, ahora ->
        when (lectura) {
            is Lectura.Datos -> {
                val vacio = lectura.peso.historial.isEmpty() && lectura.fotos.isEmpty()
                ProgresoUiState(
                    hoy = hoy,
                    cargando = false,
                    peso = lectura.peso,
                    fotos = lectura.fotos,
                    sinConexion = local.sinConexion,
                    borrando = local.borrando,
                    sinConsentimiento = !lectura.aceptado || local.sinConsentimiento,
                    marcadosSinEnviar = marcadosSinEnviar(lectura, ahora),
                    esqueleto = vacio && local.esperandoPrimeraRespuesta,
                )
            }
            Lectura.Error -> ProgresoUiState(hoy = hoy, cargando = false, errorDeLectura = true, sinConexion = local.sinConexion)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgresoUiState(hoy = hoy()))

    init {
        refrescar()
        despertarCuandoMadureLaMarca()
    }

    /**
     * Se volvió a mostrar la pantalla: si cambió el día, "hoy" y "ayer" se recalculan, y se vuelve a refrescar (también así se
     * entera de que volvió la red). La primera vez no repite el refresco de la apertura.
     */
    fun onPantallaVisible() {
        fecha.value = hoy()
        if (ultimaVezMostrada) refrescar() else ultimaVezMostrada = true
    }

    /** "Reintentar" tras un error de lectura: vuelve a leer y a refrescar. */
    fun onReintentar() {
        intentoDeLectura.update { it + 1 }
        refrescar()
    }

    /** Borra el peso de [dia], ya confirmado por el alumno. Ignora un segundo toque mientras se borra. */
    fun onBorrarPeso(dia: LocalDate) {
        if (borrado?.isActive == true) return
        local.update { it.copy(borrando = true) }
        borrado = viewModelScope.launch {
            val falla = repositorio.borrarPeso(dia).exceptionOrNull()
            local.update { it.copy(borrando = false, sinConsentimiento = it.sinConsentimiento || falla is ErrorDeProgreso.SinConsentimiento) }
            _eventos.send(
                when (falla) {
                    null -> EventoDeProgreso.PesoBorrado
                    is ErrorDeProgreso.SinConexion -> EventoDeProgreso.SinConexionParaBorrar
                    else -> EventoDeProgreso.NoSePudoBorrar
                },
            )
        }
    }

    private fun refrescar() {
        if (refresco?.isActive == true) return
        // El esqueleto no espera más que el tope: la pantalla nunca queda esperando a la red.
        val tope = viewModelScope.launch {
            delay(TOPE_DEL_ESQUELETO.toMillis())
            local.update { it.copy(esperandoPrimeraRespuesta = false) }
        }
        refresco = viewModelScope.launch {
            val falla = repositorio.refrescar().exceptionOrNull()
            tope.cancel()
            local.update {
                it.copy(
                    sinConexion = falla is ErrorDeProgreso.SinConexion,
                    // Un refresco que sale bien limpia el aviso (lo aceptó en otro lado); un fallo de red no lo toca.
                    sinConsentimiento = when (falla) {
                        null -> false
                        is ErrorDeProgreso.SinConsentimiento -> true
                        else -> it.sinConsentimiento
                    },
                    esperandoPrimeraRespuesta = false,
                )
            }
        }
    }

    /** Los pendientes que ya pasaron el antirrebote. Una foto cuenta desde que se guardó; un peso, desde que se vio pendiente. */
    private fun marcadosSinEnviar(datos: Lectura.Datos, ahora: Instant): Set<String> {
        val marcados = mutableSetOf<String>()
        for ((id, desde) in pendientes(datos)) if (!ahora.isBefore(desde + ANTIRREBOTE_SIN_ENVIAR)) marcados += id
        return marcados
    }

    private fun pendientes(datos: Lectura.Datos): List<Pair<String, Instant>> {
        val pesos = datos.peso.historial.filter { it.estado == EstadoDePeso.PENDIENTE }
            .map { it.id to pendienteDesde.getOrPut(it.id) { reloj() } }
        val fotos = datos.fotos.filter { it.estado == EstadoDeFoto.PENDIENTE_DE_SUBIDA }.map { it.id to it.creadaEn }
        return pesos + fotos
    }

    /** Vuelve a armar el estado justo cuando algún pendiente cumple el antirrebote, sin consultar el reloj cada segundo. */
    private fun despertarCuandoMadureLaMarca() {
        viewModelScope.launch {
            lectura.collectLatest { datos ->
                if (datos !is Lectura.Datos) return@collectLatest
                while (true) {
                    val ahoraMismo = reloj()
                    ahora.value = ahoraMismo
                    val espera = pendientes(datos)
                        .map { (_, desde) -> Duration.between(ahoraMismo, desde + ANTIRREBOTE_SIN_ENVIAR) }
                        .filter { !it.isNegative && !it.isZero }
                        .minOrNull() ?: break
                    delay(espera.toMillis())
                }
            }
        }
    }

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()

    private data class Local(
        val sinConexion: Boolean = false,
        val borrando: Boolean = false,
        val sinConsentimiento: Boolean = false,
        val esperandoPrimeraRespuesta: Boolean = true,
    )

    private sealed interface Lectura {
        data class Datos(val peso: ProgresoDePeso, val fotos: List<FotoDeProgreso>, val aceptado: Boolean) : Lectura
        data object Error : Lectura
    }
}
