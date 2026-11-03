package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta

/**
 * Lo que se ve como una tarjeta de la pantalla de alertas. D-160 hace que `RACHA_PERDIDA` venga junto con
 * `INACTIVIDAD` de la misma semana: se muestran en una sola tarjeta, con el largo de la racha como dato extra
 * ([racha]). "Marcar vista" las marca a las dos. El id de la tarjeta es el de [principal].
 */
data class TarjetaDeAlerta(val principal: Alerta, val racha: Alerta? = null) {

    val id: String get() = principal.id
    val estado: EstadoDeAlerta get() = principal.estado

    /** Los ids de las alertas que respalda la tarjeta. */
    val ids: List<String> get() = listOfNotNull(principal.id, racha?.id)
}

/**
 * Arma las tarjetas en el orden de la API: cada `INACTIVIDAD` se junta con la `RACHA_PERDIDA` de su misma semana y su mismo
 * estado, si la hay. Una `RACHA_PERDIDA` sin `INACTIVIDAD` (u otro tipo) va sola.
 */
internal fun agruparAlertas(alertas: List<Alerta>): List<TarjetaDeAlerta> {
    val rachasSolas = alertas.filter { it.tipo == TipoDeAlerta.RACHA_PERDIDA }.toMutableList()
    val rachaDeCadaInactividad = mutableMapOf<String, Alerta>()
    alertas.filter { it.tipo == TipoDeAlerta.INACTIVIDAD }.forEach { inactividad ->
        val racha = rachasSolas.firstOrNull { it.semanaInicio == inactividad.semanaInicio && it.estado == inactividad.estado }
        if (racha != null) {
            rachasSolas.remove(racha)
            rachaDeCadaInactividad[inactividad.id] = racha
        }
    }
    return alertas.mapNotNull { alerta ->
        val juntadaConUnaInactividad = alerta.tipo == TipoDeAlerta.RACHA_PERDIDA && rachasSolas.none { it.id == alerta.id }
        if (juntadaConUnaInactividad) null else TarjetaDeAlerta(alerta, rachaDeCadaInactividad[alerta.id])
    }
}

/** Aviso sobre una lista de alertas que ya está en pantalla porque salió de Room (engagement.md 6.4). */
enum class AvisoDeAlertas {
    Ninguno,

    /** No hay red: aviso informativo y "Marcar vista" deshabilitado, con el motivo escrito. */
    SinConexion,

    /** El servidor falló: banner de error con "Reintentar" encima de la copia. */
    ConError,
}

/** Por qué no se pudo marcar vista una tarjeta (engagement.md 6.4). */
enum class ErrorAlMarcar {
    /** Error del servidor o respuesta inesperada. */
    NoSePudo,

    /** `404`: el alumno o la alerta ya no son accesibles. */
    YaNoDisponible,
}

sealed interface PantallaDeAlertas {

    /** No hay copia en Room y el pedido sigue en curso (tope de 10 s): esqueleto. */
    data object Cargando : PantallaDeAlertas

    /** Las alertas del alumno, abiertas arriba y vistas abajo. Las dos listas vacías son el estado vacío. */
    data class Lista(val abiertas: List<TarjetaDeAlerta>, val vistas: List<TarjetaDeAlerta>) : PantallaDeAlertas

    /** Sin copia y sin red. */
    data object SinConexion : PantallaDeAlertas

    /** Sin copia y con error del servidor (o de cualquier otro tipo). */
    data object Error : PantallaDeAlertas

    /** `404`: el alumno no está disponible para este coach. */
    data object NoEncontrado : PantallaDeAlertas
}

/**
 * Estado de las alertas de un alumno. [nombre] sale del tablero cacheado (`null` si no está). [marcando] son las tarjetas
 * con un "Marcar vista" en curso y [errores], las que fallaron al marcarse.
 */
data class AlertasUiState(
    val nombre: String? = null,
    val pantalla: PantallaDeAlertas = PantallaDeAlertas.Cargando,
    val aviso: AvisoDeAlertas = AvisoDeAlertas.Ninguno,
    val marcando: Set<String> = emptySet(),
    val errores: Map<String, ErrorAlMarcar> = emptyMap(),
) {

    /** "Marcar vista" es una llamada en línea: sin red se deshabilita (6.4). */
    val puedeMarcar: Boolean get() = aviso != AvisoDeAlertas.SinConexion
}
