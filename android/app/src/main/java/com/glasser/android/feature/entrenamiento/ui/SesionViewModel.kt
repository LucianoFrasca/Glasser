package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.UltimaVez
import com.glasser.android.feature.entrenamiento.domain.progresoDeSesion
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import dagger.hilt.android.lifecycle.HiltViewModel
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sesión de entrenamiento: los ejercicios del día con lo que se hizo y lo que falta (spec §5). Todo sale de
 * Room, nunca de la red, y el estado de cada serie sale del repositorio.
 *
 * Es el único dueño de "Deshacer" y de "Finalizar". Está atado a la entrada de Sesión del grafo de
 * navegación y Registrar serie lo comparte: cuando guarda una serie avisa con [onSerieGuardada] y esta
 * pantalla ofrece deshacerla. Mientras [SesionUiState.Contenido.deshacer] no sea `null`, la serie
 * se puede deshacer desde la pantalla; qué tan tarde es demasiado lo decide el repositorio (la ventana
 * de [com.glasser.android.core.sync.VENTANA_DESHACER]) y la pantalla se limita a avisar si no se pudo.
 *
 * Los textos "Sin enviar" salen de [marcaDeEnvio] con la hora de [reloj], y el estado se vuelve a armar
 * justo cuando alguna serie pendiente la cumple ([tiempoHastaLaProximaMarca]).
 */
@HiltViewModel
class SesionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repositorio: EntrenamientoRepository,
    private val conectividad: Conectividad,
    private val reloj: () -> Instant,
) : ViewModel() {

    // Se lee el argumento de la ruta por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))
    private val acciones = MutableStateFlow(Acciones(sinConexion = !conectividad.hayConexion()))

    private val _eventos = Channel<EventoDeSesion>(Channel.BUFFERED)

    /** Avisos de una sola vez: deshacer, finalizar y sus fallas. */
    val eventos: Flow<EventoDeSesion> = _eventos.receiveAsFlow()

    val uiState: StateFlow<SesionUiState> = combine(
        repositorio.observarSesion(entrenamientoId),
        seriesConLaHora(),
        ultimaVezDeLosEjercicios(),
        acciones,
    ) { sesion, (series, ahora), ultimaVez, acciones ->
        if (sesion == null || sesion.ejercicios.isEmpty()) {
            SesionUiState.NoDisponible
        } else {
            armarContenido(sesion, series, ahora, ultimaVez, acciones)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SesionUiState.Cargando)

    /**
     * Registrar serie guardó la serie [serieId]: se ofrece deshacerla. Reemplaza a la anterior, que queda
     * guardada pero ya no se puede deshacer (deshacerla desordenaría las series).
     */
    fun onSerieGuardada(serieId: String) {
        acciones.update { it.copy(deshacerSerieId = serieId) }
    }

    /** Se volvió a mostrar la pantalla: se vuelve a consultar si hay red (es una consulta puntual, D-64). */
    fun onPantallaVisible() {
        acciones.update { it.copy(sinConexion = !conectividad.hayConexion()) }
    }

    /**
     * El `Snackbar` de [serieId] se cerró solo o la pantalla se fue: esa serie ya no se ofrece. Si mientras
     * tanto se guardó otra, no la toca.
     */
    fun onDeshacerDescartado(serieId: String) {
        acciones.update { if (it.deshacerSerieId == serieId) it.copy(deshacerSerieId = null) else it }
    }

    /** "Deshacer": borra la última serie guardada. Si ya no se puede, avisa y no borra nada. */
    fun onDeshacer() {
        val disponible = (uiState.value as? SesionUiState.Contenido)?.deshacer ?: return
        // Se saca enseguida: un segundo toque no tiene nada que deshacer. Se mira lo pedido y no el estado
        // ya armado, que puede tardar un cuadro en reflejarlo.
        if (acciones.value.deshacerSerieId != disponible.serieId) return
        onDeshacerDescartado(disponible.serieId)
        viewModelScope.launch {
            val evento = repositorio.deshacerSerie(disponible.serieId).fold(
                onSuccess = { EventoDeSesion.SerieDeshecha(disponible.numero) },
                onFailure = { EventoDeSesion.NoSePuedeDeshacer },
            )
            _eventos.send(evento)
        }
    }

    /**
     * "Finalizar entrenamiento". Si faltan series (o no hay ninguna) pregunta primero; con todo hecho
     * finaliza sin preguntar.
     */
    fun onFinalizar() {
        val contenido = uiState.value as? SesionUiState.Contenido ?: return
        if (contenido.finalizando) return
        if (contenido.seriesQueFaltan > 0) {
            acciones.update { it.copy(confirmandoFinalizar = true) }
        } else {
            finalizar()
        }
    }

    fun onSeguirEntrenando() {
        acciones.update { it.copy(confirmandoFinalizar = false) }
    }

    fun onConfirmarFinalizar() {
        if (!acciones.value.confirmandoFinalizar) return
        acciones.update { it.copy(confirmandoFinalizar = false) }
        finalizar()
    }

    private fun finalizar() {
        if (acciones.value.finalizando) return
        acciones.update { it.copy(finalizando = true) }
        viewModelScope.launch {
            repositorio.finalizar(entrenamientoId).fold(
                // Se queda en "finalizando": la pantalla se va y no hay nada más que tocar.
                onSuccess = { _eventos.send(EventoDeSesion.Finalizada) },
                onFailure = {
                    acciones.update { acciones -> acciones.copy(finalizando = false) }
                    _eventos.send(EventoDeSesion.NoSePudoFinalizar)
                },
            )
        }
    }

    /**
     * Las series de la sesión junto con la hora, que se vuelve a leer justo cuando alguna serie pendiente
     * pasa a mostrar "Sin enviar". Termina de emitir cuando ninguna va a cambiar sola.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun seriesConLaHora(): Flow<Pair<List<SerieRegistrada>, Instant>> =
        repositorio.observarSeries(entrenamientoId).flatMapLatest { series ->
            flow {
                while (true) {
                    val ahora = reloj()
                    emit(series to ahora)
                    val espera = tiempoHastaLaProximaMarca(series, ahora) ?: break
                    delay(espera.toMillis().coerceAtLeast(1))
                }
            }
        }

    /** "Última vez" de cada ejercicio de la copia del día (ids del catálogo). */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ultimaVezDeLosEjercicios(): Flow<Map<String, UltimaVez>> =
        repositorio.observarSesion(entrenamientoId)
            .map { sesion -> sesion?.ejercicios?.map { it.ejercicioId }.orEmpty() }
            .distinctUntilChanged()
            .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyMap()) else repositorio.observarUltimaVez(ids) }

    private fun armarContenido(
        sesion: SesionDeEntrenamiento,
        series: List<SerieRegistrada>,
        ahora: Instant,
        ultimaVez: Map<String, UltimaVez>,
        acciones: Acciones,
    ): SesionUiState.Contenido {
        val progreso = progresoDeSesion(sesion.ejercicios, series)
        val ejercicios = sesion.ejercicios.mapIndexed { indice, ejercicio ->
            val delEjercicio = series.filter { it.ejercicioRutinaId == ejercicio.id }.sortedBy { it.orden }
            val progresoDelEjercicio = progreso.ejercicios[indice]
            EjercicioDeSesion(
                ejercicioRutinaId = ejercicio.id,
                numero = indice + 1,
                nombre = ejercicio.nombre,
                estado = when {
                    progresoDelEjercicio.completo -> EstadoDeEjercicio.COMPLETO
                    indice == progreso.indiceDelActual -> EstadoDeEjercicio.ACTUAL
                    else -> EstadoDeEjercicio.PENDIENTE
                },
                seriesPlanificadas = ejercicio.series,
                repeticionesMin = ejercicio.repeticionesMin,
                repeticionesMax = ejercicio.repeticionesMax,
                descansoSegundos = ejercicio.descansoSegundos,
                ultimaVez = ultimaVez[ejercicio.ejercicioId]?.primera?.let {
                    UltimaVezDeEjercicio(it.pesoCentesimasKg, it.repeticiones)
                },
                cargaSugeridaKg = ejercicio.cargaSugeridaKg,
                nota = ejercicio.nota,
                series = delEjercicio.mapIndexed { posicion, serie ->
                    SerieDeSesion(
                        numero = posicion + 1,
                        pesoCentesimasKg = serie.pesoCentesimasKg,
                        repeticiones = serie.repeticiones,
                        rir = serie.rir,
                        marca = marcaDeEnvio(serie, ahora),
                    )
                },
            )
        }
        val actual = progreso.indiceDelActual?.let { ejercicios[it] }
        val deshacer = acciones.deshacerSerieId?.let { serieId ->
            val serie = series.firstOrNull { it.id == serieId } ?: return@let null
            val ejercicio = ejercicios.firstOrNull { it.ejercicioRutinaId == serie.ejercicioRutinaId } ?: return@let null
            val numero = series
                .filter { it.ejercicioRutinaId == serie.ejercicioRutinaId && it.orden <= serie.orden }
                .size
            DeshacerDisponible(serieId, ejercicio.ejercicioRutinaId, ejercicio.nombre, numero)
        }
        return SesionUiState.Contenido(
            posicionDelDia = sesion.posicionDelDia + 1,
            nombreDelDia = sesion.nombreDelDia,
            ejercicios = ejercicios,
            sinConexion = acciones.sinConexion,
            proxima = actual?.let { ProximaSerie(it.ejercicioRutinaId, it.nombre, it.seriesHechas + 1) },
            seriesQueFaltan = progreso.seriesQueFaltan,
            hayAlgunaSerie = progreso.seriesRegistradas > 0,
            deshacer = deshacer,
            confirmandoFinalizar = acciones.confirmandoFinalizar,
            finalizando = acciones.finalizando || sesion.finalizadoEn != null,
        )
    }

    /** Lo que la pantalla fue pidiendo y todavía no terminó, fuera de lo que sale de Room. */
    private data class Acciones(
        val sinConexion: Boolean,
        val deshacerSerieId: String? = null,
        val confirmandoFinalizar: Boolean = false,
        val finalizando: Boolean = false,
    )
}
