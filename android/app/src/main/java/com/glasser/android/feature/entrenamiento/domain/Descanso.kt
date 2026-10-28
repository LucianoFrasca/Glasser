package com.glasser.android.feature.entrenamiento.domain

import java.time.Duration
import java.time.Instant

/**
 * Descanso entre series de la sesión en curso (spec 7, D-82). Se guarda el instante absoluto en que
 * termina ([finEn]) y no un contador: la cuenta atrás se deriva de la hora, así es fiel al reloj aunque
 * la app se cierre o la pantalla se bloquee.
 *
 * - [serieId]: la serie recién registrada que lo abrió.
 * - [total]: duración completa del descanso, contando cada "+30 s"; es la base de la barra de progreso.
 * - [avisoDado]: ya se avisó que terminó (la notificación o la apertura de la app después del fin). Al
 *   volver no se repite el aviso.
 */
data class Descanso(
    val entrenamientoId: String,
    val serieId: String,
    val finEn: Instant,
    val total: Duration,
    val avisoDado: Boolean,
)

/** Estados del cronómetro (spec 7.6). "Omitido" no es un estado: al omitir, el descanso deja de existir. */
enum class FaseDeDescanso {
    /** Queda más de [LimitesDescanso.POR_TERMINAR]. */
    CORRIENDO,

    /** Quedan [LimitesDescanso.POR_TERMINAR] o menos, sin llegar a cero. */
    POR_TERMINAR,

    /** Llegó a cero. */
    TERMINADO,
}

/**
 * Lo que muestra el cronómetro en un instante.
 *
 * - [restante]: en segundos enteros, redondeado hacia arriba (con 0,4 s muestra 00:01 y solo muestra
 *   00:00 cuando terminó). Nunca pasa de [LimitesDescanso.MAXIMO] ni del total.
 * - [progreso]: fracción del descanso que ya pasó, de 0 a 1.
 * - [puedeSumar30s]: con [LimitesDescanso.TOPE_PARA_SUMAR] o más de restante, "+30 s" queda deshabilitado.
 */
data class EstadoDeDescanso(
    val fase: FaseDeDescanso,
    val restante: Duration,
    val progreso: Float,
    val puedeSumar30s: Boolean,
)

/** Límites del cronómetro (spec 7.6). */
object LimitesDescanso {
    /** El máximo de descanso que carga el coach: el restante nunca lo supera. */
    val MAXIMO: Duration = Duration.ofSeconds(600)

    /** Lo que suma "+30 s". */
    val SUMA: Duration = Duration.ofSeconds(30)

    /** Desde este restante (9:30) "+30 s" queda deshabilitado, para no pasar de [MAXIMO]. */
    val TOPE_PARA_SUMAR: Duration = MAXIMO.minus(SUMA)

    /** Con este restante o menos el cronómetro pasa a "Ya casi". */
    val POR_TERMINAR: Duration = Duration.ofSeconds(10)
}

/** Restante en milisegundos, entre 0 y el menor de [Descanso.total] y [LimitesDescanso.MAXIMO]. */
private fun Descanso.restanteMillis(ahora: Instant): Long {
    val tope = minOf(total, LimitesDescanso.MAXIMO).toMillis()
    // Un reloj atrasado a mano podría dar más que el total: se acota igual.
    return Duration.between(ahora, finEn).toMillis().coerceIn(0L, tope)
}

/** Segundos enteros hacia arriba: el número llega a 00:00 solo cuando terminó. */
private fun segundosHaciaArriba(millis: Long): Long = (millis + 999) / 1000

/** El estado del cronómetro en [ahora]. Función pura: la hora entra por parámetro. */
fun Descanso.estadoEn(ahora: Instant): EstadoDeDescanso {
    val restanteMillis = restanteMillis(ahora)
    val restante = Duration.ofSeconds(segundosHaciaArriba(restanteMillis))
    val totalMillis = total.toMillis()
    val progreso = if (totalMillis <= 0) 1f else (1f - restanteMillis.toFloat() / totalMillis).coerceIn(0f, 1f)
    val fase = when {
        restanteMillis == 0L -> FaseDeDescanso.TERMINADO
        restante <= LimitesDescanso.POR_TERMINAR -> FaseDeDescanso.POR_TERMINAR
        else -> FaseDeDescanso.CORRIENDO
    }
    return EstadoDeDescanso(fase, restante, progreso, puedeSumar30s = restante < LimitesDescanso.TOPE_PARA_SUMAR)
}

/**
 * El descanso con "+30 s" aplicado en [ahora]: el fin se corre 30 s desde el restante actual (si ya
 * terminó, quedan 30 s y vuelve a correr), el total suma 30 s y el aviso vuelve a quedar pendiente.
 * `null` si "+30 s" está deshabilitado ([EstadoDeDescanso.puedeSumar30s]): así el restante nunca pasa
 * de [LimitesDescanso.MAXIMO].
 */
fun Descanso.sumar30s(ahora: Instant): Descanso? {
    if (!estadoEn(ahora).puedeSumar30s) return null
    return copy(
        finEn = ahora.plusMillis(restanteMillis(ahora)).plus(LimitesDescanso.SUMA),
        total = total.plus(LimitesDescanso.SUMA),
        avisoDado = false,
    )
}

/**
 * Cuánto descansa el alumno después de registrar [serie], o `null` si no hay cronómetro (spec 7.6): su
 * ejercicio tiene descanso de 0 s, no queda ninguna serie por hacer después de ella
 * ([ProgresoDeSesion.siguienteTras]: cumplió el último objetivo pendiente del día) o no es de un ejercicio de la
 * sesión. Un extra y una serie por encima del objetivo de un planificado siempre tienen serie siguiente, así que
 * descansan lo suyo aunque el día esté completo (D-96, spec 13.5, D-100). [ejercicios] son los de la sesión
 * ([ejerciciosDeLaSesion]) y [series] ya incluye [serie]. Nunca pasa de [LimitesDescanso.MAXIMO].
 */
fun descansoTrasSerie(
    ejercicios: List<EjercicioEnSesion>,
    series: List<SerieRegistrada>,
    serie: SerieRegistrada,
): Duration? {
    val ejercicio = ejercicios.deLaSerie(serie) ?: return null
    if (ejercicio.descansoSegundos <= 0) return null
    if (progresoDeSesion(ejercicios, series).siguienteTras(ejercicio.id) == null) return null
    return minOf(Duration.ofSeconds(ejercicio.descansoSegundos.toLong()), LimitesDescanso.MAXIMO)
}
