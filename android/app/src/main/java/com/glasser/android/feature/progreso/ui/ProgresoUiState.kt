package com.glasser.android.feature.progreso.ui

import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import java.time.LocalDate

/** Progreso sin ningún peso: lo que hay antes de que Room responda y cuando el alumno todavía no registró nada. */
internal val SIN_PESOS = ProgresoDePeso(
    historial = emptyList(),
    actual = null,
    variacionDesdeInicioDecimas = null,
    variacionDesdeAnteriorDecimas = null,
)

/**
 * Estado de la pantalla Progreso (docs/diseno/progreso.md 6.1). Todo sale de Room: la red solo refresca.
 *
 * @property cargando Room todavía no respondió: la pantalla no dibuja nada (ni spinner ni un "vacío" falso).
 * @property hoy la fecha local del celular, para decir "hoy" y "ayer".
 * @property sinConexion el último refresco falló por falta de red. Lo local se ve igual.
 * @property errorDeLectura no se pudo leer el progreso del celular (raro).
 * @property borrando hay un borrado en curso: se ignoran los toques repetidos.
 * @property sinConsentimiento el alumno todavía no aceptó el consentimiento (marca local o un `409` del backend, D-146): sin él no se
 *   ofrece la cámara ni la galería.
 * @property marcadosSinEnviar los ids de pesos y fotos pendientes que ya llevan "Sin enviar": pasaron 5 s sin sincronizar (D-148), para que
 *   con señal la marca no parpadee. Lo que el backend rechazó no espera: se ve al instante.
 * @property esqueleto es la primera vez, Room está vacío y se espera la primera respuesta de la red, con tope de 10 s (D-148).
 */
data class ProgresoUiState(
    val hoy: LocalDate,
    val cargando: Boolean = true,
    val peso: ProgresoDePeso = SIN_PESOS,
    val fotos: List<FotoDeProgreso> = emptyList(),
    val sinConexion: Boolean = false,
    val errorDeLectura: Boolean = false,
    val borrando: Boolean = false,
    val sinConsentimiento: Boolean = false,
    val marcadosSinEnviar: Set<String> = emptySet(),
    val esqueleto: Boolean = false,
) {
    /** Pesos y fotos pendientes que ya muestran "Sin enviar". */
    val sinEnviar: Int
        get() = peso.historial.count { it.estado == EstadoDePeso.PENDIENTE && it.id in marcadosSinEnviar } +
            fotos.count { it.estado == EstadoDeFoto.PENDIENTE_DE_SUBIDA && it.id in marcadosSinEnviar }

    /** Pesos que el backend rechazó (4xx): no se reenvían. */
    val pesosRechazados: Int get() = peso.historial.count { it.estado == EstadoDePeso.ERROR }

    /** Fotos que el backend rechazó (4xx) o cuyo archivo ya no está: no se reintentan. */
    val fotosRechazadas: Int get() = fotos.count { it.estado == EstadoDeFoto.ERROR }

    /** El alumno todavía no registró ni un peso ni una foto. */
    val vacio: Boolean get() = peso.historial.isEmpty() && fotos.isEmpty()
}

/** Avisos de una sola vez de Progreso. */
sealed interface EventoDeProgreso {

    /** Se borró el peso: la lista ya no lo tiene. */
    data object PesoBorrado : EventoDeProgreso

    /** Borrar necesita red y no hay (D-132): no se tocó nada. */
    data object SinConexionParaBorrar : EventoDeProgreso

    /** El borrado falló por otro motivo: no se tocó nada. */
    data object NoSePudoBorrar : EventoDeProgreso
}

/** Lo que Registrar peso y Nueva foto le avisan a Progreso al volver, para mostrarlo en su `Snackbar`. */
enum class AvisoDeProgreso { PESO_GUARDADO, PESO_GUARDADO_SIN_CONEXION, FOTO_GUARDADA, FOTO_GUARDADA_SIN_CONEXION }

/** El peso como se ve: un pendiente que todavía no pasó el antirrebote de 5 s se ve como ya enviado, sin "Sin enviar" (D-148). */
internal fun RegistroDePeso.mostradoCon(marcados: Set<String>): RegistroDePeso =
    if (estado == EstadoDePeso.PENDIENTE && id !in marcados) copy(estado = EstadoDePeso.ENVIADO) else this

/** La foto como se ve: una pendiente que todavía no pasó el antirrebote de 5 s se ve como subida, sin "Sin enviar" (D-148). */
internal fun FotoDeProgreso.mostradaCon(marcados: Set<String>): FotoDeProgreso =
    if (estado == EstadoDeFoto.PENDIENTE_DE_SUBIDA && id !in marcados) copy(estado = EstadoDeFoto.SUBIDA) else this
