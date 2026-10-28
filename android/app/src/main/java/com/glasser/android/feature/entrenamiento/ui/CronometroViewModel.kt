package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.core.sync.VENTANA_DESHACER
import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.deLaSerie
import com.glasser.android.feature.entrenamiento.domain.estadoEn
import com.glasser.android.feature.entrenamiento.domain.progresoDeSesion
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Tiempo que el estado sigue calculándose con la pantalla en segundo plano antes de frenar el tic. */
private const val ESPERA_DE_SEGUNDO_PLANO_MS = 5_000L

/**
 * Cronómetro de descanso (spec §7). La cuenta atrás sale del instante absoluto de fin que guarda
 * [DescansoRepository] y de la hora de [reloj], nunca de un contador: el estado se vuelve a armar justo cuando
 * el número cambia de segundo ([milisHastaElProximoTic]) y el tic se frena cuando no hay nada que cambie solo.
 * Todo sale de Room, sin red.
 *
 * Es dueño de su propio "Serie guardada · Deshacer": se ofrece durante la ventana real de 10 s de la serie que
 * abrió el descanso ([VENTANA_DESHACER]), contada desde que se registró, y no más. Deshacer corta el descanso
 * (lo hace [EntrenamientoRepository.deshacerSerie]) y vuelve a Sesión sin cronómetro.
 *
 * La pantalla se va sola (evento [EventoDeCronometro.Volver]) cuando el descanso deja de existir: omitido,
 * cortado por registrar la serie siguiente, deshecho o finalizada la sesión.
 */
@HiltViewModel
class CronometroViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val descansos: DescansoRepository,
    private val repositorio: EntrenamientoRepository,
    private val reloj: () -> Instant,
) : ViewModel() {

    // Se lee el argumento de la ruta por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))
    private val acciones = MutableStateFlow(Acciones())

    private val _eventos = Channel<EventoDeCronometro>(Channel.BUFFERED)

    /** Avisos de una sola vez: salir, abrir Registrar serie, deshacer y el fin del descanso. */
    val eventos: Flow<EventoDeCronometro> = _eventos.receiveAsFlow()

    // Lo que ya se vio en esta suscripción. Se reinicia al volver a la pantalla: si el descanso terminó mientras
    // no se veía, no hay transición en vivo y la háptica no se repite.
    private var faseVista: FaseDeDescanso? = null
    private var avisoDeSalida = false

    val uiState: StateFlow<CronometroUiState> = combine(
        descansos.observar(),
        repositorio.observarSesion(entrenamientoId),
        repositorio.observarSeries(entrenamientoId),
        acciones,
    ) { descanso, sesion, series, acciones -> Lectura(descanso, sesion, series, acciones) }
        .conElTic()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(ESPERA_DE_SEGUNDO_PLANO_MS), CronometroUiState.Cargando)

    /**
     * Se mostró la pantalla (al abrir y al volver a la app): relee el descanso. Si terminó mientras no se veía,
     * lo da por avisado sin repetir el aviso; si todavía corre, vuelve a programar el aviso (D-84).
     */
    fun onPantallaVisible() {
        faseVista = null
        viewModelScope.launch { descansos.reabrir() }
    }

    /** "+30 s". Si ya no se puede (quedan 9:30 o más, o no hay descanso) no hace nada: el botón ya estaba deshabilitado. */
    fun onSumar30s() {
        if (acciones.value.saliendo) return
        viewModelScope.launch { descansos.sumar30s() }
    }

    /** "Omitir descanso": lo corta y vuelve a Sesión. */
    fun onOmitir() {
        if (!empezarASalir()) return
        viewModelScope.launch {
            descansos.omitir()
            _eventos.send(EventoDeCronometro.Volver)
        }
    }

    /** "Registrar serie {k}": corta lo que quede del descanso y abre Registrar serie de la próxima serie. */
    fun onRegistrarSerie() {
        val contenido = uiState.value as? CronometroUiState.Contenido ?: return
        if (!empezarASalir()) return
        viewModelScope.launch {
            // Si no se pudo cortar, igual se sigue: registrar la serie siguiente corta el descanso.
            descansos.omitir()
            _eventos.send(EventoDeCronometro.AbrirRegistrarSerie(contenido.siguiente.ejercicioRutinaId))
        }
    }

    /** "Deshacer": borra la serie recién guardada, corta el descanso y vuelve a Sesión. Si ya no se puede, avisa. */
    fun onDeshacer() {
        val disponible = (uiState.value as? CronometroUiState.Contenido)?.deshacer ?: return
        if (!empezarASalir()) return
        viewModelScope.launch {
            repositorio.deshacerSerie(disponible.serieId).fold(
                onSuccess = { _eventos.send(EventoDeCronometro.SerieDeshecha(disponible.numero)) },
                onFailure = {
                    // La oferta se retira: no hay otra serie para deshacer y el descanso sigue.
                    acciones.update { it.copy(saliendo = false, deshacerDescartado = true) }
                    _eventos.send(EventoDeCronometro.NoSePuedeDeshacer)
                },
            )
        }
    }

    /** Marca que la pantalla se va. `false` si ya se estaba yendo: un segundo toque no hace nada. */
    private fun empezarASalir(): Boolean = !acciones.getAndUpdate { it.copy(saliendo = true) }.saliendo

    /**
     * Arma el estado con la hora y lo vuelve a armar cuando algo cambia solo: el número al cambiar de segundo
     * y el fin de la ventana de deshacer. Se frena cuando ninguna de las dos va a cambiar.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<Lectura>.conElTic(): Flow<CronometroUiState> = flatMapLatest { lectura ->
        flow {
            while (true) {
                val ahora = reloj()
                val armado = armar(lectura, ahora)
                avisarSiCorresponde(lectura, armado, ahora)
                // Al irse por una acción propia (omitir, deshacer, registrar) se queda el último contenido hasta que
                // la pantalla se cierre, sin parpadear en "Cargando".
                if (armado != null || !lectura.acciones.saliendo) emit(armado ?: CronometroUiState.Cargando)
                val espera = armado?.let { proximoTic(lectura, it, ahora) } ?: break
                delay(espera.coerceAtLeast(1L))
            }
        }
    }

    private fun armar(lectura: Lectura, ahora: Instant): CronometroUiState.Contenido? {
        val descanso = lectura.descanso ?: return null
        val sesion = lectura.sesion ?: return null
        val serie = lectura.series.firstOrNull { it.id == descanso.serieId } ?: return null
        val ejercicio = sesion.ejercicios.deLaSerie(serie) ?: return null
        val siguiente = progresoDeSesion(sesion.ejercicios, lectura.series).siguienteTras(ejercicio.id) ?: return null
        val ejercicioSiguiente = sesion.ejercicios.firstOrNull { it.id == siguiente.ejercicioEnSesionId } ?: return null
        // Un extra no tiene "de {n}": el Cronómetro lo muestra con la pantalla de la 10d (D-96).
        val de = siguiente.de ?: return null
        val estado = descanso.estadoEn(ahora)
        val numeroDeLaSerie = lectura.series.count { ejercicio.incluye(it) && it.orden <= serie.orden }
        return CronometroUiState.Contenido(
            serie = SerieRegistradaEnDescanso(
                numero = numeroDeLaSerie,
                ejercicioNombre = ejercicio.nombre,
                pesoCentesimasKg = serie.pesoCentesimasKg,
                repeticiones = serie.repeticiones,
                rir = serie.rir,
            ),
            fase = estado.fase,
            restanteSegundos = estado.restante.seconds.toInt(),
            progreso = estado.progreso,
            totalSegundos = descanso.total.seconds.toInt(),
            puedeSumar30s = estado.puedeSumar30s && !lectura.acciones.saliendo,
            siguiente = SiguienteDelCronometro(
                ejercicioRutinaId = siguiente.ejercicioEnSesionId,
                ejercicioNombre = ejercicioSiguiente.nombre,
                numero = siguiente.numero,
                de = de,
                cambiaDeEjercicio = siguiente.ejercicioEnSesionId != ejercicio.id,
            ),
            deshacer = if (lectura.acciones.deshacerDescartado || !dentroDeLaVentana(serie, ahora)) {
                null
            } else {
                DeshacerDisponible(serie.id, ejercicio.id, ejercicio.nombre, numeroDeLaSerie)
            },
        )
    }

    /**
     * Efectos de ver el estado: sin descanso que mostrar, la pantalla se va (una sola vez, y no si ya se está
     * yendo por una acción); al pasar a TERMINADO en vivo, háptica de confirmación. Si la primera lectura ya es
     * TERMINADO (se abrió o se volvió después del fin), no hay háptica.
     */
    private suspend fun avisarSiCorresponde(lectura: Lectura, armado: CronometroUiState.Contenido?, ahora: Instant) {
        if (armado == null) {
            if (!lectura.acciones.saliendo && !avisoDeSalida) {
                avisoDeSalida = true
                _eventos.send(EventoDeCronometro.Volver)
            }
            return
        }
        val anterior = faseVista
        faseVista = armado.fase
        if (anterior != null && anterior != FaseDeDescanso.TERMINADO && armado.fase == FaseDeDescanso.TERMINADO) {
            _eventos.send(EventoDeCronometro.TerminoEnVivo)
        }
    }

    /** Milisegundos hasta que algo cambie solo, o `null` si nada va a cambiar. */
    private fun proximoTic(lectura: Lectura, armado: CronometroUiState.Contenido, ahora: Instant): Long? {
        val delNumero = lectura.descanso?.let { milisHastaElProximoTic(it, ahora) }
        val delDeshacer = if (armado.deshacer != null) {
            lectura.series.firstOrNull { it.id == lectura.descanso?.serieId }
                ?.let { Duration.between(ahora, it.realizadaEn.plus(VENTANA_DESHACER)).toMillis() }
        } else {
            null
        }
        return listOfNotNull(delNumero, delDeshacer).minOrNull()
    }

    /**
     * La ventana real de 10 s de la serie, contada desde que se registró. Un reloj corrido hacia atrás no la
     * alarga: no se ofrece más de [VENTANA_DESHACER].
     */
    private fun dentroDeLaVentana(serie: SerieRegistrada, ahora: Instant): Boolean {
        val queda = Duration.between(ahora, serie.realizadaEn.plus(VENTANA_DESHACER))
        return queda > Duration.ZERO && queda <= VENTANA_DESHACER
    }

    private data class Lectura(
        val descanso: Descanso?,
        val sesion: SesionDeEntrenamiento?,
        val series: List<SerieRegistrada>,
        val acciones: Acciones,
    )

    private data class Acciones(
        val saliendo: Boolean = false,
        val deshacerDescartado: Boolean = false,
    )
}
