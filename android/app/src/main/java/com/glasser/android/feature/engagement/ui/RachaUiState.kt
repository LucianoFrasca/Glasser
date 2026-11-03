package com.glasser.android.feature.engagement.ui

import com.glasser.android.feature.engagement.domain.Racha
import java.time.Duration

/** Cuántos días activos tiene la barra de la semana (de lunes a domingo). */
internal const val DIAS_DE_LA_SEMANA = 7

/**
 * Qué muestra la tarjeta de racha de Hoy (engagement.md 6.1). Siempre sale de Room: la red solo la actualiza y nunca
 * hace esperar a Hoy.
 */
sealed interface RachaUiState {

    /** Room está vacío y el primer intento de bajarla sigue en curso (tope de 10 s): esqueleto. */
    data object Cargando : RachaUiState

    /**
     * Hay una racha en Room. [actualizacion] dice si hay que avisar que el dato puede estar viejo y
     * [hayPendientes] si hay registros sin enviar: la racha no se mueve hasta que se sincronicen (0.3).
     */
    data class Contenido(
        val racha: Racha,
        val actualizacion: Actualizacion = Actualizacion.AlDia,
        val hayPendientes: Boolean = false,
    ) : RachaUiState

    /** Nunca se bajó la racha y el intento falló: "No pudimos mostrar tu racha." con "Reintentar". */
    data class SinDatos(val sinConexion: Boolean) : RachaUiState
}

/** Qué pasó con el último intento de actualizar la racha cuando ya hay una copia en Room. */
enum class Actualizacion {
    /** Sin intento fallido: no se muestra "Actualizado hace…" (0.4). */
    AlDia,

    /** El último intento falló por falta de red: "Actualizado hace…", sin aviso de error. */
    SinConexion,

    /** El último intento falló por otro motivo: "No pudimos actualizar tu racha." y "Actualizado hace…". */
    ConError,
}

/** Cuánto hace que se bajó un dato, ya redondeado como lo dice la tarjeta (0.4). */
internal sealed interface Antiguedad {
    data object MenosDeUnMinuto : Antiguedad
    data class Minutos(val cantidad: Long) : Antiguedad
    data class Horas(val cantidad: Long) : Antiguedad
    data object Ayer : Antiguedad
    data class Dias(val cantidad: Long) : Antiguedad
}

/** Redondea hacia abajo; una duración negativa (reloj atrasado) cuenta como "menos de 1 minuto". */
internal fun antiguedadDe(transcurrido: Duration): Antiguedad {
    val minutos = transcurrido.toMinutes()
    val horas = transcurrido.toHours()
    val dias = transcurrido.toDays()
    return when {
        minutos < 1 -> Antiguedad.MenosDeUnMinuto
        minutos < 60 -> Antiguedad.Minutos(minutos)
        horas < 24 -> Antiguedad.Horas(horas)
        dias < 2 -> Antiguedad.Ayer
        else -> Antiguedad.Dias(dias)
    }
}
