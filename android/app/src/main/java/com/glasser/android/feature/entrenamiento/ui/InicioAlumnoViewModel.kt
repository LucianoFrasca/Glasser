package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.auth.domain.SesionRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
import com.glasser.android.feature.rutinas.domain.Rutina
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo máximo de espera cuando el alumno todavía no tiene ninguna rutina en el celular. */
internal const val TOPE_DE_DESCARGA_MS = 10_000L

/**
 * ViewModel de Hoy y Entrenar, que comparten el estado de la rutina (se crea una sola vez por grafo
 * del alumno). La rutina se lee siempre de Room con [RutinaAlumnoRepository.observar]; la red solo
 * la refresca y nunca bloquea la pantalla: al crearse llama a [RutinaAlumnoRepository.sincronizar]
 * y, si el alumno ya tenía una rutina, el resultado no se nota salvo por el indicador de conexión.
 *
 * Hasta que Room responde por primera vez el estado es [EstadoRutinaAlumno.Inicializando]: las
 * pantallas no pintan nada, para no mostrar un spinner ni "Todo sincronizado" que no corresponden.
 *
 * También concentra el cierre de sesión provisorio de Hoy. El logout nunca se bloquea y conserva los
 * registros sin enviar (D-57); la navegación a Login la dispara el cambio de sesión, no este
 * ViewModel. La conectividad se consulta al abrir el diálogo de cierre, no al crear el ViewModel (D-64).
 */
@HiltViewModel
class InicioAlumnoViewModel @Inject constructor(
    private val rutinaRepository: RutinaAlumnoRepository,
    private val sesionRepository: SesionRepository,
    private val conectividad: Conectividad,
) : ViewModel() {

    private val sincronizacion = MutableStateFlow(Sincronizacion())
    private val cierreDeSesion = MutableStateFlow<CierreDeSesion>(CierreDeSesion.NoPedido)
    private var trabajoDeSincronizacion: Job? = null

    private val _sinConexionAlRevisar = Channel<Unit>(Channel.BUFFERED)

    /** Una sola vez por cada intento pedido por el alumno que falla por falta de conexión. */
    val sinConexionAlRevisar: Flow<Unit> = _sinConexionAlRevisar.receiveAsFlow()

    private val _errorAlCerrarSesion = Channel<Unit>(Channel.BUFFERED)

    /** Una sola vez por cada cierre de sesión que falló: el botón vuelve a estar disponible. */
    val errorAlCerrarSesion: Flow<Unit> = _errorAlCerrarSesion.receiveAsFlow()

    val uiState: StateFlow<InicioAlumnoUiState> = combine(
        rutinaRepository.observar(),
        sesionRepository.sesionActual().map { it?.nombre?.primerNombre() },
        sesionRepository.registrosSinSincronizar(),
        sincronizacion,
        cierreDeSesion,
    ) { rutina, nombre, registros, sync, cierre ->
        InicioAlumnoUiState(
            nombre = nombre,
            rutina = estadoDeRutina(rutina?.takeIf { it.dias.isNotEmpty() }, sync),
            sinConexion = sync.resultado == Resultado.SIN_CONEXION,
            revisando = sync.enCurso && sync.resultado != null,
            registros = registros,
            confirmandoCierre = cierre is CierreDeSesion.Preguntando,
            cierreSinConexion = (cierre as? CierreDeSesion.Preguntando)?.sinConexion == true,
            cerrandoSesion = cierre == CierreDeSesion.Cerrando,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, InicioAlumnoUiState())

    init {
        sincronizar(avisarSiNoHayConexion = false)
    }

    /** "Volver a revisar" y "Reintentar". */
    fun onReintentar() = sincronizar(avisarSiNoHayConexion = true)

    /** Abre el diálogo de confirmación; ahí mismo se consulta si hay conexión (D-64). */
    fun onCerrarSesion() {
        if (cierreDeSesion.value != CierreDeSesion.NoPedido) return
        cierreDeSesion.value = CierreDeSesion.Preguntando(sinConexion = !conectividad.hayConexion())
    }

    fun onCancelarCierreDeSesion() {
        cierreDeSesion.update { if (it is CierreDeSesion.Preguntando) CierreDeSesion.NoPedido else it }
    }

    fun onConfirmarCierreDeSesion() {
        if (cierreDeSesion.value !is CierreDeSesion.Preguntando) return
        cierreDeSesion.value = CierreDeSesion.Cerrando
        viewModelScope.launch {
            try {
                sesionRepository.logout()
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                // Si el logout falla, el botón tiene que volver a estar disponible y el alumno tiene que enterarse.
                cierreDeSesion.value = CierreDeSesion.NoPedido
                _errorAlCerrarSesion.send(Unit)
            }
        }
    }

    private fun sincronizar(avisarSiNoHayConexion: Boolean) {
        if (trabajoDeSincronizacion?.isActive == true) return
        sincronizacion.update { it.copy(enCurso = true) }
        trabajoDeSincronizacion = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) { rutinaRepository.sincronizar() }
                ?.fold(
                    onSuccess = { Resultado.EXITOSA },
                    onFailure = { error ->
                        if (error is ErrorDeRutinaAlumno.SinConexion) Resultado.SIN_CONEXION else Resultado.ERROR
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
            if (avisarSiNoHayConexion && resultado == Resultado.SIN_CONEXION) _sinConexionAlRevisar.send(Unit)
        }
    }

    private fun estadoDeRutina(
        rutina: Rutina?,
        sync: Sincronizacion,
    ): EstadoRutinaAlumno = when {
        rutina != null -> EstadoRutinaAlumno.ConRutina(rutina)
        sync.resultado == null -> EstadoRutinaAlumno.Cargando
        // El servidor ya dijo que no hay rutina: un intento sin conexión después no lo desmiente.
        sync.exitosaAlgunaVez && sync.resultado != Resultado.ERROR -> EstadoRutinaAlumno.SinRutina
        sync.resultado == Resultado.SIN_CONEXION -> EstadoRutinaAlumno.NuncaDescargadaSinConexion
        else -> EstadoRutinaAlumno.ErrorDeDescarga
    }

    private enum class Resultado { EXITOSA, SIN_CONEXION, ERROR }

    private sealed interface CierreDeSesion {
        data object NoPedido : CierreDeSesion

        /** @property sinConexion no había conexión en el momento de abrir el diálogo. */
        data class Preguntando(val sinConexion: Boolean) : CierreDeSesion

        data object Cerrando : CierreDeSesion
    }

    /**
     * @property resultado resultado del último intento terminado, `null` si todavía no terminó ninguno.
     * @property exitosaAlgunaVez algún intento terminó bien: sabemos qué dice el servidor de la rutina.
     */
    private data class Sincronizacion(
        val enCurso: Boolean = true,
        val resultado: Resultado? = null,
        val exitosaAlgunaVez: Boolean = false,
    )
}

/** "Tomás Medina" pasa a "Tomás". Un nombre vacío o en blanco no tiene primer nombre: `null`. */
private fun String.primerNombre(): String? = trim().substringBefore(' ').takeIf { it.isNotBlank() }
