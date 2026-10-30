package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import java.time.Duration
import java.time.Instant

/*
 * Reglas del entrenamiento como funciones puras (D-79): sin Room, sin red y sin reloj propio (la hora
 * entra por parámetro), así se prueban sin Android.
 */

/**
 * Rangos de una serie. Son los del backend (`LimitesEntrenamiento`, D-44); si el backend los cambia,
 * cambia esto. Todos los rangos son inclusivos.
 */
object LimitesEntrenamiento {

    /** Peso en centésimas de kg: de 0 (peso corporal) a 999,99 kg. */
    val PESO_CENTESIMAS_KG: IntRange = 0..99_999

    val REPETICIONES: IntRange = 1..100

    /** RIR, si se anota. No es obligatorio aunque el ejercicio lo pida (RIR no bloqueante). */
    val RIR: IntRange = 0..5

    /** Series por sesión: el `orden` va de 1 a este tope. */
    const val SERIES_MAXIMAS: Int = 200

    /**
     * Una sesión cuya última serie (o su inicio, sin series) quedó más atrás que esto se considera
     * abandonada: al finalizarla se cierra en esa hora y no en la del momento (spec 0.7, D-79).
     */
    val UMBRAL_SESION_ABANDONADA: Duration = Duration.ofHours(3)
}

/** El error de la primera regla que [serie] no cumple, o `null` si es válida. El RIR `null` siempre vale. */
fun validarSerie(serie: NuevaSerie): ErrorDeEntrenamiento? = when {
    serie.pesoCentesimasKg !in LimitesEntrenamiento.PESO_CENTESIMAS_KG -> ErrorDeEntrenamiento.PesoFueraDeRango()
    serie.repeticiones !in LimitesEntrenamiento.REPETICIONES -> ErrorDeEntrenamiento.RepeticionesFueraDeRango()
    serie.rir != null && serie.rir !in LimitesEntrenamiento.RIR -> ErrorDeEntrenamiento.RirFueraDeRango()
    else -> null
}

/**
 * Día que toca (spec 3.3): el de la posición siguiente a la del último entrenamiento finalizado
 * ([posicionDelUltimoFinalizado], desde 0) en la rutina vigente, o el Día 1 si no hay historial, si
 * el último fue el último día o si esa posición no existe en la versión vigente (el último
 * entrenamiento pudo ser de una versión anterior: se toma solo su posición). `null` si no hay rutina
 * o no tiene días. La sesión en curso, si existe, la resuelve la pantalla antes que esto.
 */
fun diaSugerido(rutina: Rutina?, posicionDelUltimoFinalizado: Int?): DiaDeRutina? {
    val dias = rutina?.dias.orEmpty()
    if (dias.isEmpty()) return null
    val siguiente = posicionDelUltimoFinalizado?.plus(1) ?: 0
    return dias.getOrNull(siguiente) ?: dias.first()
}

/**
 * "La última vez" por ejercicio (spec 5.8 y 6.3): para cada `ejercicioId` de [series], las series de
 * la sesión finalizada más reciente en que lo hizo (por inicio; si empatan, por id), ordenadas. Un
 * ejercicio sin series no aparece. [series] son solo de sesiones finalizadas del alumno.
 */
fun ultimaVezPorEjercicio(series: List<SerieAnterior>): Map<String, UltimaVez> =
    series.groupBy { it.ejercicioId }.mapValues { (ejercicioId, delEjercicio) ->
        val ultima = delEjercicio.maxWith(compareBy<SerieAnterior>({ it.sesionIniciadaEn }, { it.entrenamientoId }))
        UltimaVez(
            ejercicioId = ejercicioId,
            series = delEjercicio.filter { it.entrenamientoId == ultima.entrenamientoId }.sortedBy { it.orden },
        )
    }

/**
 * Hora en que se cierra una sesión al tocar "Finalizar" (D-79). La referencia es la última serie, o el
 * inicio si no hay series. Si desde la referencia pasaron más de [LimitesEntrenamiento.UMBRAL_SESION_ABANDONADA]
 * (la sesión quedó abandonada), se cierra en la referencia; si no, en [ahora]. Nunca antes del inicio
 * ni de la última serie, aunque el reloj del teléfono haya vuelto atrás: el backend rechaza un cierre
 * anterior al inicio.
 */
fun instanteDeCierre(iniciadoEn: Instant, ultimaSerieEn: Instant?, ahora: Instant): Instant {
    val referencia = maxOf(ultimaSerieEn ?: iniciadoEn, iniciadoEn)
    val abandonada = Duration.between(referencia, ahora) > LimitesEntrenamiento.UMBRAL_SESION_ABANDONADA
    return if (abandonada) referencia else maxOf(ahora, referencia)
}

/**
 * Suma los conteos de la cola (spec 0.5): series pendientes y rechazadas, si hay otras operaciones sin enviar
 * (las comidas pendientes también cuentan como otras, para que Hoy diga "Hay datos sin enviar") y, aparte,
 * comidas pendientes y rechazadas (D-105).
 */
fun estadoDeEnvio(conteos: List<ConteoEnCola>): EstadoDeEnvio = EstadoDeEnvio(
    seriesSinEnviar = contar(conteos, OperacionEnCola.SERIE, rechazada = false),
    hayOtrasOperacionesSinEnviar = conteos.any { it.operacion != OperacionEnCola.SERIE && !it.rechazada && it.cantidad > 0 },
    seriesRechazadas = contar(conteos, OperacionEnCola.SERIE, rechazada = true),
    comidasSinEnviar = contar(conteos, OperacionEnCola.COMIDA, rechazada = false),
    comidasRechazadas = contar(conteos, OperacionEnCola.COMIDA, rechazada = true),
)

private fun contar(conteos: List<ConteoEnCola>, operacion: OperacionEnCola, rechazada: Boolean): Int =
    conteos.filter { it.operacion == operacion && it.rechazada == rechazada }.sumOf { it.cantidad }
