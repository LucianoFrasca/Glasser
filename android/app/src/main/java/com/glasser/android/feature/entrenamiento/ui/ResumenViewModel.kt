package com.glasser.android.feature.entrenamiento.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.auth.domain.SesionRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.duracionDeSesion
import com.glasser.android.feature.entrenamiento.domain.volumenTotalKg
import com.glasser.android.navigation.ARGUMENTO_ENTRENAMIENTO_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Resumen del entrenamiento que se acaba de finalizar (spec §8): volumen total, series y duración, más la
 * línea de sincronización de ese entrenamiento. Todo sale de Room y se lee por el id de la sesión, no
 * buscando "la que está en curso", que ya no existe. La sesión se finaliza en Sesión, no acá.
 *
 * La conexión es una consulta puntual (D-64), al crearse y cada vez que la pantalla vuelve a verse con
 * [onPantallaVisible]: solo decide entre "Se envía cuando haya conexión." y "Enviando…".
 */
@HiltViewModel
class ResumenViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    repositorio: EntrenamientoRepository,
    sesionRepository: SesionRepository,
    private val conectividad: Conectividad,
) : ViewModel() {

    // Se lee el argumento de la ruta por su nombre: `toRoute` necesita un Bundle y no corre en tests de JVM.
    private val entrenamientoId = checkNotNull(savedStateHandle.get<String>(ARGUMENTO_ENTRENAMIENTO_ID))
    private val sinConexion = MutableStateFlow(!conectividad.hayConexion())

    val uiState: StateFlow<ResumenUiState> = combine(
        repositorio.observarSesion(entrenamientoId),
        repositorio.observarSeries(entrenamientoId),
        repositorio.observarEstadoDeEnvio().map { it.hayOtrasOperacionesSinEnviar }.distinctUntilChanged(),
        sesionRepository.sesionActual().map { it?.primerNombre }.distinctUntilChanged(),
        sinConexion,
    ) { sesion, series, hayOtrasOperaciones, nombre, sinRed ->
        armarContenido(sesion, series, hayOtrasOperaciones, nombre, sinRed)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ResumenUiState.Cargando)

    /** Se volvió a mostrar la pantalla: se vuelve a consultar si hay red. */
    fun onPantallaVisible() {
        sinConexion.value = !conectividad.hayConexion()
    }

    private fun armarContenido(
        sesion: SesionDeEntrenamiento?,
        series: List<SerieRegistrada>,
        hayOtrasOperaciones: Boolean,
        nombre: String?,
        sinRed: Boolean,
    ): ResumenUiState {
        val finalizadoEn = sesion?.finalizadoEn ?: return ResumenUiState.NoDisponible
        val rechazadas = series.count { it.envio == EstadoEnvioSerie.RECHAZADA }
        val faltaEnviar = hayOtrasOperaciones || series.any { it.envio == EstadoEnvioSerie.PENDIENTE }
        return ResumenUiState.Contenido(
            nombre = nombre,
            posicionDelDia = sesion.posicionDelDia + 1,
            nombreDelDia = sesion.nombreDelDia,
            volumenKg = volumenTotalKg(series),
            series = series.size,
            duracion = duracionDelResumen(duracionDeSesion(sesion.iniciadoEn, finalizadoEn)),
            seriesRechazadas = rechazadas,
            ejerciciosCambiados = sesion.ejercicios.count { it.origen == OrigenDeEjercicio.REEMPLAZO && series.any(it::incluye) },
            ejerciciosExtra = sesion.ejercicios.count { it.origen == OrigenDeEjercicio.EXTRA && series.any(it::incluye) },
            envio = when {
                faltaEnviar && sinRed -> EnvioDelResumen.GUARDADO_SIN_CONEXION
                faltaEnviar -> EnvioDelResumen.ENVIANDO
                // Con series rechazadas y nada pendiente, el banner ya lo dice: no hay línea ni "enviado".
                rechazadas == 0 -> EnvioDelResumen.ENVIADO
                else -> null
            },
        )
    }
}
