package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import java.time.Instant

/** Aviso sobre un tablero que ya está en pantalla porque salió de Room (engagement.md 6.3). */
enum class AvisoDeTablero {
    /** Sin aviso: el dato está fresco. */
    Ninguno,

    /** No hay red: banner informativo "Mostrando los últimos datos". */
    SinConexion,

    /** El servidor falló: banner de error con "Reintentar" encima de la lista. */
    ConError,
}

/** Lo que muestra el cuerpo del tablero. */
sealed interface ContenidoDeTablero {

    /** No hay copia en Room y el pedido sigue en curso (tope de 10 s): esqueleto. */
    data object Cargando : ContenidoDeTablero

    /** El coach no tiene alumnos activos con consentimiento. */
    data object Vacio : ContenidoDeTablero

    /**
     * Los alumnos agrupados (engagement.md 4.3): [paraMirar] son los inactivos o con alertas abiertas y [alDia] el
     * resto. Cada grupo conserva el orden por nombre con el que viene la API.
     */
    data class Alumnos(val paraMirar: List<AlumnoEnTablero>, val alDia: List<AlumnoEnTablero>) : ContenidoDeTablero

    /** Sin copia y sin red. */
    data object SinConexion : ContenidoDeTablero

    /** Sin copia y con error del servidor (o de cualquier otro tipo). */
    data object Error : ContenidoDeTablero
}

/**
 * Estado del tablero. [actualizadoEn] es cuándo se bajó la copia que se ve (`null` sin copia) y [actualizando] indica
 * que hay un pedido en curso: con la copia vieja (más de 1 minuto) se avisa "Actualizado hace…" (engagement.md 0.4).
 * [confirmandoCierre] muestra el diálogo de cierre de sesión y [cerrandoSesion] deshabilita el botón mientras corre.
 */
data class TableroUiState(
    val contenido: ContenidoDeTablero = ContenidoDeTablero.Cargando,
    val aviso: AvisoDeTablero = AvisoDeTablero.Ninguno,
    val actualizadoEn: Instant? = null,
    val actualizando: Boolean = true,
    val confirmandoCierre: Boolean = false,
    val cerrandoSesion: Boolean = false,
)
