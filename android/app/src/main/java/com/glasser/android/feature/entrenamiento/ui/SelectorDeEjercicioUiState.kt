package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular

/** Para qué se abre el selector de ejercicios del alumno (docs/diseno/entrenamiento.md §13.2). */
sealed interface ModoDelSelector {

    /** Suma un ejercicio extra a la sesión. */
    data object Agregar : ModoDelSelector

    /** Cambia el ejercicio planificado [ejercicioRutinaId], que todavía no tiene series. */
    data class Cambiar(val ejercicioRutinaId: String) : ModoDelSelector
}

/** Qué se ve en el cuerpo del selector. */
enum class VistaDelSelector {
    /** Todavía no respondió Room o es la primera descarga del catálogo, que nunca bajó. */
    Cargando,

    /** El catálogo nunca bajó y no hay conexión: "Todavía no bajamos los ejercicios". */
    SinConexion,

    /** El catálogo nunca bajó y la descarga falló por otra causa: "No pudimos bajar los ejercicios". */
    Error,

    /** El servidor no tiene ejercicios (raro). */
    CatalogoVacio,

    SinResultados,
    Lista,
}

/**
 * Estado del selector de ejercicios del alumno. La lista sale siempre de la copia local del catálogo (Room): con
 * ella el selector abre al instante y sin red. [ejercicios] es `null` hasta que llega la primera lectura y
 * [hayCopiaLocal] dice si el catálogo local tiene algo, sin filtros.
 *
 * @property ejercicioACambiar en [ModoDelSelector.Cambiar], el nombre del ejercicio que se cambia; `null` al agregar.
 * @property grupoSeleccionadoId el grupo del filtro. Al cambiar parte con el del ejercicio original.
 * @property idsEnLaSesion ejercicios del catálogo que ya están en la sesión (planificados, reemplazos y extras):
 * no se pueden elegir, para no tener dos tarjetas del mismo ejercicio.
 * @property sincronizando hay una descarga del catálogo en curso.
 * @property sincronizoAlgunaVez ya terminó al menos un intento de descarga en esta visita a la sesión.
 * @property errorSincro cómo terminó el último intento; solo importa si no hay copia local.
 */
data class SelectorDeEjercicioUiState(
    val modo: ModoDelSelector? = null,
    val ejercicioACambiar: String? = null,
    val texto: String = "",
    val grupoSeleccionadoId: String? = null,
    val grupos: List<GrupoMuscular> = emptyList(),
    val ejercicios: List<Ejercicio>? = null,
    val hayCopiaLocal: Boolean? = null,
    val idsEnLaSesion: Set<String> = emptySet(),
    val sincronizando: Boolean = false,
    val sincronizoAlgunaVez: Boolean = false,
    val errorSincro: ErrorDeCatalogo? = null,
) {
    val hayFiltros: Boolean get() = texto.isNotBlank() || grupoSeleccionadoId != null

    val vista: VistaDelSelector
        get() = when {
            modo == null || ejercicios == null || hayCopiaLocal == null -> VistaDelSelector.Cargando
            hayCopiaLocal && ejercicios.isEmpty() -> VistaDelSelector.SinResultados
            hayCopiaLocal -> VistaDelSelector.Lista
            // Sin copia local: spinner hasta el primer intento; después el mensaje, que sigue ahí mientras se reintenta.
            !sincronizoAlgunaVez -> VistaDelSelector.Cargando
            errorSincro is ErrorDeCatalogo.SinConexion -> VistaDelSelector.SinConexion
            errorSincro != null -> VistaDelSelector.Error
            else -> VistaDelSelector.CatalogoVacio
        }
}

/** Avisos de una sola vez del selector. */
sealed interface EventoDelSelector {

    /** Se cambió el ejercicio [ejercicioRutinaId]: [nombreAnterior] por [nombreNuevo]. Hay que volver a Sesión. */
    data class Cambiado(
        val ejercicioRutinaId: String,
        val nombreAnterior: String,
        val nombreNuevo: String,
    ) : EventoDelSelector

    /** Se eligió [ejercicioId] para sumarlo como extra: hay que abrir Registrar serie de ese ejercicio. */
    data class ElegidoParaAgregar(val ejercicioId: String) : EventoDelSelector

    /** No se pudo escribir el cambio en el celular: el selector sigue abierto. */
    data object NoSePudoCambiar : EventoDelSelector

    /** "Reintentar" sin conexión: se avisa al instante, sin esperar un tiempo de espera. */
    data object SinConexion : EventoDelSelector
}
