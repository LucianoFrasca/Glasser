package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.ResumenSemanal
import java.time.LocalDate

/** Cuántas semanas hacia atrás de la última cerrada se puede navegar (el backend no guarda más, D-163). */
internal const val SEMANAS_HACIA_ATRAS = 12L

/** Aviso sobre un resumen que ya está en pantalla porque salió de Room (engagement.md 6.2). */
enum class AvisoDeResumen {
    /** Sin aviso. */
    Ninguno,

    /** No hay red: "Actualizado hace…", sin banner de error. */
    SinConexion,

    /** El servidor falló: banner de error con "Reintentar" encima de la copia. */
    ConError,
}

/** Lo que muestra el cuerpo de "Tu semana" para la semana que se está viendo. */
sealed interface ContenidoDeSemana {

    /** No hay copia en Room y el pedido sigue en curso (tope de 10 s): esqueleto. */
    data object Cargando : ContenidoDeSemana

    data class Resumen(val resumen: ResumenSemanal, val aviso: AvisoDeResumen = AvisoDeResumen.Ninguno) : ContenidoDeSemana

    /** `204` en la última semana cerrada: todavía no hay ninguna semana para mostrar. */
    data object SinResumenTodavia : ContenidoDeSemana

    /** `204` al navegar a una semana anterior. */
    data object SinResumenDeEsaSemana : ContenidoDeSemana

    /** `409`: el alumno todavía no aceptó el consentimiento de datos de salud. */
    data object SinConsentimiento : ContenidoDeSemana

    /**
     * `404`: el alumno ya no está disponible para el coach (ajeno, pausado, de baja o sin consentimiento). Solo lo
     * produce el resumen del coach; el alumno no lo ve.
     */
    data object NoDisponible : ContenidoDeSemana

    /** Sin copia y sin red. */
    data object SinConexion : ContenidoDeSemana

    /** Sin copia y con error del servidor (o de cualquier otro tipo). */
    data object Error : ContenidoDeSemana
}

/**
 * Estado de "Tu semana". [semana] es el lunes que se ve y [ultimaCerrada] el de la última semana cerrada (la actual
 * está en curso y no tiene resumen). [hayRegistrosSinEnviar] solo importa en la última cerrada (6.2).
 */
data class TuSemanaUiState(
    val semana: LocalDate,
    val ultimaCerrada: LocalDate,
    val contenido: ContenidoDeSemana = ContenidoDeSemana.Cargando,
    val hayRegistrosSinEnviar: Boolean = false,
) {

    val esLaUltimaCerrada: Boolean get() = !semana.isBefore(ultimaCerrada)

    /** "Semana siguiente" se deshabilita en la última cerrada. */
    val puedeIrALaSiguiente: Boolean get() = !esLaUltimaCerrada

    /** "Semana anterior" se deshabilita a las 12 semanas o al llegar a una semana sin resumen. */
    val puedeIrALaAnterior: Boolean
        get() = semana.isAfter(ultimaCerrada.minusWeeks(SEMANAS_HACIA_ATRAS)) &&
            contenido != ContenidoDeSemana.SinResumenDeEsaSemana &&
            contenido != ContenidoDeSemana.SinResumenTodavia &&
            contenido != ContenidoDeSemana.SinConsentimiento &&
            contenido != ContenidoDeSemana.NoDisponible

    /** El vacío total no tiene botones de semana (6.2): no hay ninguna semana para recorrer. */
    val mostrarNavegacion: Boolean
        get() = contenido != ContenidoDeSemana.SinResumenTodavia &&
            contenido != ContenidoDeSemana.SinConsentimiento &&
            contenido != ContenidoDeSemana.NoDisponible
}
