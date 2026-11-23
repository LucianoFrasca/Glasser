package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.auth.domain.SesionRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.engagement.domain.EngagementAlumnoRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.ui.Actualizacion
import com.glasser.android.feature.engagement.ui.RachaUiState
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.Rutina
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Mínimo entre dos refrescos de la racha al abrir Hoy. */
internal val ANTIRREBOTE_DE_RACHA: Duration = Duration.ofSeconds(60)

/** Tiempo máximo de espera cuando el alumno todavía no tiene ninguna rutina en el celular. */
internal const val TOPE_DE_DESCARGA_MS = 10_000L

/**
 * ViewModel de Hoy y Entrenar, que comparten el estado de la rutina (se crea una sola vez por grafo
 * del alumno). La rutina se lee siempre de Room con [RutinaAlumnoRepository.observar]; la red solo
 * la refresca y nunca bloquea la pantalla: al crearse llama a [RutinaAlumnoRepository.sincronizar]
 * y, si el alumno ya tenía una rutina, el resultado no se nota salvo por el indicador de conexión.
 * También refresca el catálogo de ejercicios ([EjercicioRepository.sincronizar]) en segundo plano, sin
 * mostrar nada: lo usa la sesión para reemplazar o sumar ejercicios sin red.
 *
 * Hasta que Room responde por primera vez el estado es [EstadoRutinaAlumno.Inicializando]: las
 * pantallas no pintan nada, para no mostrar un spinner ni "Todo sincronizado" que no corresponden.
 *
 * Además arma la sesión en curso y el día que toca desde [EntrenamientoRepository] (siempre de Room) y
 * crea la sesión con [onEmpezar]: hay una sola por vez y el botón no se puede volver a tocar mientras
 * se crea. La navegación a Sesión y a Registrar serie la dispara [eventosDeInicio], no este ViewModel.
 *
 * El estado de envío sale de [EntrenamientoRepository.observarEstadoDeEnvio]: series sin enviar, otras
 * operaciones sin enviar y series rechazadas. La fila de "sin enviar" de Hoy aparece con retraso
 * ([RETARDO_DE_PENDIENTE_EN_HOY]) para que con señal no parpadee; el diálogo de cierre de sesión cuenta todo
 * lo pendiente, también lo retenido para deshacer, y los rechazos se muestran sin retraso.
 *
 * También concentra el cierre de sesión provisorio de Hoy. El logout nunca se bloquea y conserva los
 * registros sin enviar (D-57); la navegación a Login la dispara el cambio de sesión, no este
 * ViewModel. La conectividad se consulta al abrir el diálogo de cierre, no al crear el ViewModel (D-64), y además
 * se sigue en vivo para el aviso de sin conexión de Hoy: aparece al perder la red y, al recuperarla, se vuelve a
 * sincronizar para que el aviso no quede pegado al último intento (D-186).
 */
@HiltViewModel
class InicioAlumnoViewModel @Inject constructor(
    private val rutinaRepository: RutinaAlumnoRepository,
    private val entrenamientoRepository: EntrenamientoRepository,
    private val sesionRepository: SesionRepository,
    private val conectividad: Conectividad,
    private val catalogo: EjercicioRepository,
    private val engagement: EngagementAlumnoRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    private val sincronizacion = MutableStateFlow(Sincronizacion())
    private val cierreDeSesion = MutableStateFlow<CierreDeSesion>(CierreDeSesion.NoPedido)
    private val empezando = MutableStateFlow(false)
    private var trabajoDeSincronizacion: Job? = null
    private val refrescoDeRacha = MutableStateFlow(RefrescoDeRacha.SIN_INTENTAR)
    private var trabajoDeRacha: Job? = null
    private var ultimoRefrescoDeRacha: Instant? = null

    private val _sinConexionAlRevisar = Channel<Unit>(Channel.BUFFERED)

    /** Una sola vez por cada intento pedido por el alumno que falla por falta de conexión. */
    val sinConexionAlRevisar: Flow<Unit> = _sinConexionAlRevisar.receiveAsFlow()

    private val _errorAlCerrarSesion = Channel<Unit>(Channel.BUFFERED)

    /** Una sola vez por cada cierre de sesión que falló: el botón vuelve a estar disponible. */
    val errorAlCerrarSesion: Flow<Unit> = _errorAlCerrarSesion.receiveAsFlow()

    private val _eventosDeInicio = Channel<EventoDeInicio>(Channel.BUFFERED)

    /** Una sola vez por cada intento de empezar: la sesión creada o el aviso de que no se pudo. */
    val eventosDeInicio: Flow<EventoDeInicio> = _eventosDeInicio.receiveAsFlow()

    private val estadoDeEnvio: Flow<EstadoDeEnvio> = entrenamientoRepository.observarEstadoDeEnvio()
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    /** Si ya pasó el retraso de la fila de pendiente; el estado de envío en sí llega siempre al instante. */
    private val pendienteVisible: Flow<Boolean> = estadoDeEnvio
        .map { it.hayPendientes }
        .distinctUntilChanged()
        .conRetrasoAlAparecer(RETARDO_DE_PENDIENTE_EN_HOY.toMillis())

    private val envio: Flow<Pair<EstadoDeEnvio, Boolean>> = combine(estadoDeEnvio, pendienteVisible, ::Pair)

    /** La red del celular en vivo. Compartida para registrar un solo callback y no perder ningún cambio. */
    private val hayRed: Flow<Boolean> = conectividad.observarConexion()
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    private val sincronizacionYRed: Flow<Pair<Sincronizacion, Boolean>> = combine(sincronizacion, hayRed, ::Pair)

    private val estadoDeLaRutina: Flow<InicioAlumnoUiState> = combine(
        rutinaRepository.observar(),
        sesionRepository.sesionActual().map { it?.primerNombre },
        envio,
        sincronizacionYRed,
        cierreDeSesion,
    ) { rutina, nombre, (envioActual, visible), (sync, conRed), cierre ->
        InicioAlumnoUiState(
            nombre = nombre,
            rutina = estadoDeRutina(rutina?.takeIf { it.dias.isNotEmpty() }, sync),
            // Sin red ahora, o el último intento no llegó al servidor: el aviso sigue hasta que un intento salga bien.
            sinConexion = !conRed || sync.resultado == Resultado.SIN_CONEXION,
            revisando = sync.enCurso && sync.resultado != null,
            envio = envioActual,
            pendienteVisible = visible,
            confirmandoCierre = cierre is CierreDeSesion.Preguntando,
            cierreSinConexion = (cierre as? CierreDeSesion.Preguntando)?.sinConexion == true,
            cerrandoSesion = cierre == CierreDeSesion.Cerrando,
        )
    }

    /** La tarjeta de racha: de Room, con el resultado del último refresco y si hay registros sin enviar (0.3). */
    private val racha: Flow<RachaUiState> = combine(
        engagement.observarRacha(),
        refrescoDeRacha,
        envio,
    ) { copia, refresco, (envioActual, visible) ->
        val hayPendientes = visible && (envioActual.registrosSinEnviar > 0 || envioActual.hayOtrasOperacionesSinEnviar)
        when {
            copia != null -> RachaUiState.Contenido(
                racha = copia,
                actualizacion = when (refresco) {
                    RefrescoDeRacha.SIN_CONEXION -> Actualizacion.SinConexion
                    RefrescoDeRacha.ERROR -> Actualizacion.ConError
                    else -> Actualizacion.AlDia
                },
                hayPendientes = hayPendientes,
            )
            refresco == RefrescoDeRacha.SIN_CONEXION -> RachaUiState.SinDatos(sinConexion = true)
            refresco == RefrescoDeRacha.ERROR -> RachaUiState.SinDatos(sinConexion = false)
            else -> RachaUiState.Cargando
        }
    }

    val uiState: StateFlow<InicioAlumnoUiState> = combine(
        estadoDeLaRutina,
        entrenamientoRepository.observarDiaSugerido(),
        entrenamientoEnCurso(),
        empezando,
        racha,
    ) { estado, diaSugerido, entrenamiento, creando, rachaActual ->
        estado.copy(
            racha = rachaActual,
            rutina = estado.rutina.conDiaSugerido(diaSugerido),
            entrenamiento = entrenamiento,
            empezando = creando,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, InicioAlumnoUiState())

    init {
        sincronizar(avisarSiNoHayConexion = false)
        // El catálogo para reemplazar o sumar ejercicios en la sesión (D-97): se refresca en segundo plano, sin
        // estado en la pantalla. Si falla (sin red), se busca en el que ya está en el celular.
        viewModelScope.launch { catalogo.sincronizar() }
        viewModelScope.launch {
            var habiaRed: Boolean? = null
            hayRed.collect { hay ->
                if (hay && habiaRed == false) alRecuperarLaRed()
                habiaRed = hay
            }
        }
    }

    /**
     * Volvió la red: lo que falló o quedó a medio hacer sin conexión se reintenta, así el aviso refleja la
     * situación de ahora y no la del último intento. Un intento en curso se cancela porque arrancó sin red y
     * terminaría marcando sin conexión cuando ya la hay. Los registros del alumno no pasan por acá: los envía
     * la cola de salida (WorkManager).
     */
    private fun alRecuperarLaRed() {
        val sync = sincronizacion.value
        if (sync.enCurso || sync.resultado == Resultado.SIN_CONEXION) {
            trabajoDeSincronizacion?.cancel()
            sincronizar(avisarSiNoHayConexion = false)
        }
        val refresco = refrescoDeRacha.value
        if (refresco == RefrescoDeRacha.EN_CURSO || refresco == RefrescoDeRacha.SIN_CONEXION) {
            trabajoDeRacha?.cancel()
            refrescarRacha(reloj())
        }
    }

    /**
     * Se abrió (o se volvió a mostrar) Hoy: informa la zona horaria y baja la racha, a lo sumo una vez cada
     * [ANTIRREBOTE_DE_RACHA] para no martillar al ir y volver de Entrenar (engagement.md 0.2). Nunca bloquea Hoy.
     */
    fun onHoyVisible() {
        val ahora = reloj()
        val ultimo = ultimoRefrescoDeRacha
        if (ultimo != null && Duration.between(ultimo, ahora) < ANTIRREBOTE_DE_RACHA) return
        refrescarRacha(ahora)
    }

    /** "Reintentar" de la tarjeta de racha sin copia: no espera el antirrebote. */
    fun onReintentarRacha() = refrescarRacha(reloj())

    /** "Volver a revisar" y "Reintentar". */
    fun onReintentar() = sincronizar(avisarSiNoHayConexion = true)

    /**
     * "Empezá" en el día [diaRutinaId] de la rutina vigente: crea la sesión y avisa por
     * [eventosDeInicio] para abrir Registrar serie del primer ejercicio. Si ya hay una en curso, o falla
     * por cualquier motivo, avisa [EventoDeInicio.NoSePudoEmpezar] y no navega. Ignora un segundo toque
     * mientras se crea la sesión.
     */
    fun onEmpezar(diaRutinaId: String) {
        if (empezando.value) return
        val dia = (uiState.value.rutina as? EstadoRutinaAlumno.ConRutina)?.rutina?.dias
            ?.firstOrNull { it.id == diaRutinaId }
        val primerEjercicio = dia?.ejercicios?.firstOrNull()
        if (primerEjercicio == null) {
            _eventosDeInicio.trySend(EventoDeInicio.NoSePudoEmpezar)
            return
        }
        empezando.value = true
        viewModelScope.launch {
            val resultado = entrenamientoRepository.iniciar(diaRutinaId)
            val evento = resultado.fold(
                onSuccess = { entrenamientoId -> EventoDeInicio.SesionIniciada(entrenamientoId, primerEjercicio.id) },
                onFailure = { EventoDeInicio.NoSePudoEmpezar },
            )
            empezando.value = false
            _eventosDeInicio.send(evento)
        }
    }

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

    private fun refrescarRacha(ahora: Instant) {
        if (trabajoDeRacha?.isActive == true) return
        ultimoRefrescoDeRacha = ahora
        refrescoDeRacha.value = RefrescoDeRacha.EN_CURSO
        trabajoDeRacha = viewModelScope.launch {
            // La zona es mejor esfuerzo: si falla se vuelve a intentar la próxima vez y no cambia lo que se ve.
            val resultado = withTimeoutOrNull(TOPE_DE_DESCARGA_MS) {
                engagement.informarZonaHoraria()
                engagement.refrescarRacha()
            }
            refrescoDeRacha.value = resultado?.fold(
                onSuccess = { RefrescoDeRacha.EXITOSO },
                onFailure = { error ->
                    if (error is ErrorDeEngagement.SinConexion) RefrescoDeRacha.SIN_CONEXION else RefrescoDeRacha.ERROR
                },
            ) ?: RefrescoDeRacha.ERROR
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

    /** La sesión en curso con su avance, o `null` si no hay. Las series se leen de Room, no de la red. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun entrenamientoEnCurso(): Flow<EntrenamientoEnCurso?> =
        entrenamientoRepository.observarEnCurso().flatMapLatest { sesion ->
            if (sesion == null) {
                flowOf(null)
            } else {
                entrenamientoRepository.observarSeries(sesion.id).map { series -> sesion.enCurso(series.size) }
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

    private enum class RefrescoDeRacha { SIN_INTENTAR, EN_CURSO, EXITOSO, SIN_CONEXION, ERROR }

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

/**
 * Deja pasar `false` al instante y retrasa [retrasoMs] cada `true` que llega después de la primera emisión: si
 * vuelve a `false` antes, nunca se ve. La primera emisión no se retrasa: lo que ya estaba pendiente al abrir
 * la app se muestra enseguida, no es un parpadeo.
 */
private fun Flow<Boolean>.conRetrasoAlAparecer(retrasoMs: Long): Flow<Boolean> = channelFlow {
    var primera = true
    collectLatest { valor ->
        if (valor && !primera) delay(retrasoMs)
        primera = false
        send(valor)
    }
}

/** Lo que Hoy y Entrenar hacen después de tocar "Empezá" (spec 3.7 y 4.7). */
sealed interface EventoDeInicio {

    /** La sesión [entrenamientoId] ya está creada: se abre Sesión y, encima, Registrar serie de [ejercicioRutinaId]. */
    data class SesionIniciada(val entrenamientoId: String, val ejercicioRutinaId: String) : EventoDeInicio

    /** No se creó la sesión (ya había una en curso o falló al escribir): un aviso breve, sin navegar. */
    data object NoSePudoEmpezar : EventoDeInicio
}

/** Marca el día que toca. Si Room todavía no lo informó o no está en la rutina, queda el Día 1 (sin historial). */
private fun EstadoRutinaAlumno.conDiaSugerido(diaSugerido: DiaDeRutina?): EstadoRutinaAlumno {
    if (this !is EstadoRutinaAlumno.ConRutina) return this
    val posicion = rutina.dias.indexOfFirst { it.id == diaSugerido?.id }
    return copy(posicionDiaSugerido = posicion.coerceAtLeast(0))
}

private fun SesionDeEntrenamiento.enCurso(seriesHechas: Int) = EntrenamientoEnCurso(
    id = id,
    versionRutina = versionRutina,
    posicionDelDia = posicionDelDia,
    nombreDelDia = nombreDelDia,
    seriesHechas = seriesHechas,
    // Las que piden los del día y sus reemplazos: un extra no tiene objetivo (D-96).
    seriesTotales = ejercicios.sumOf { it.objetivo?.series ?: 0 },
    horaDeInicio = iniciadoEn.atZone(ZoneId.systemDefault()).toLocalTime(),
)
