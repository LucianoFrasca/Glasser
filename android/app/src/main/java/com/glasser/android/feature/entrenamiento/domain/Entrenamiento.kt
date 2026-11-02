package com.glasser.android.feature.entrenamiento.domain

import java.time.Instant

/**
 * Sesión de entrenamiento del alumno, tal como quedó registrada en el dispositivo (D-76).
 *
 * - [diaRutinaId] y [versionRutina]: el día y la versión de la rutina con que se hizo (regla 4).
 * - [posicionDelDia]: posición del día en esa versión, desde 0. [nombreDelDia] es el que cargó el
 *   coach, que puede estar vacío (la pantalla resuelve "Día N", D-49).
 * - [ejercicios]: los de la sesión ([ejerciciosDeLaSesion]): los de la copia del día al empezar, en el
 *   orden de la rutina y con los reemplazos que hizo el alumno, y después sus extras (D-37, D-96). La copia
 *   no cambia aunque el coach guarde otra versión, y los cambios del alumno nunca tocan la rutina.
 * - [finalizadoEn]: `null` mientras está en curso.
 */
data class SesionDeEntrenamiento(
    val id: String,
    val diaRutinaId: String,
    val versionRutina: Int,
    val posicionDelDia: Int,
    val nombreDelDia: String,
    val ejercicios: List<EjercicioEnSesion>,
    val iniciadoEn: Instant,
    val finalizadoEn: Instant?,
)

/**
 * Una serie registrada. [ejercicioId] es el del catálogo con lo que se hizo y [ejercicioRutinaId] el
 * planificado que ocupa (el de la copia del día, también si lo reemplazó), o `null` si es de un extra (D-37). [pesoCentesimasKg] es el peso en centésimas de kg (`6250` son 62,5 kg), entero para
 * no arrastrar errores de punto flotante. [rir] `null` es "no lo anotó", no 0.
 */
data class SerieRegistrada(
    val id: String,
    val entrenamientoId: String,
    val ejercicioId: String,
    val ejercicioRutinaId: String?,
    val orden: Int,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    val realizadaEn: Instant,
    val envio: EstadoEnvioSerie,
)

/** Si el backend ya tiene la serie. La pantalla elige el texto ("Sin enviar", "No se pudo enviar"). */
enum class EstadoEnvioSerie {
    /** El backend la aceptó. */
    ENVIADA,

    /** Todavía no salió (sin conexión, reintentando o dentro de la ventana para deshacer). */
    PENDIENTE,

    /** El backend la rechazó de forma definitiva: queda solo en el celular y no se reenvía (D-79). */
    RECHAZADA,
}

/**
 * Lo que carga el alumno para registrar una serie de un ejercicio de la sesión ([ejercicioEnSesionId], el
 * [EjercicioEnSesion.id]: planificado, reemplazo o extra). El orden, la fecha, el ejercicio del catálogo y el
 * planificado que ocupa los pone el repositorio.
 */
data class NuevaSerie(
    val ejercicioEnSesionId: String,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
)

/** Una serie de una sesión anterior ya finalizada, para "La última vez". */
data class SerieAnterior(
    val entrenamientoId: String,
    val ejercicioId: String,
    val orden: Int,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
    val sesionIniciadaEn: Instant,
)

/**
 * "La última vez" de un ejercicio (spec 5.8 y 6.3): las series de la última sesión finalizada en que lo
 * hizo, en orden. Nunca está vacía.
 */
data class UltimaVez(
    val ejercicioId: String,
    val series: List<SerieAnterior>,
) {
    init {
        require(series.isNotEmpty()) { "La última vez de un ejercicio tiene al menos una serie" }
    }

    /** La primera serie: la del texto "Última vez: {peso} kg × {reps}". */
    val primera: SerieAnterior get() = series.first()

    /** La serie número [numero] (desde 1) de esa sesión, para precargar la del mismo número; `null` si no la hizo. */
    fun serieNumero(numero: Int): SerieAnterior? = series.getOrNull(numero - 1)
}

/**
 * Estado de envío de lo que registró el alumno de la sesión (spec 0.5). La unidad es la serie: iniciar
 * o finalizar una sesión, el consentimiento y las comidas no suman a [seriesSinEnviar], solo encienden
 * [hayOtrasOperacionesSinEnviar] ("Hay datos sin enviar"), así los textos de Hoy no cambian. [seriesRechazadas]
 * son las que el backend rechazó de forma definitiva. Las comidas además se cuentan aparte para Nutrición
 * (spec de nutrición 0.8, D-105): [comidasSinEnviar] y [comidasRechazadas].
 */
data class EstadoDeEnvio(
    val seriesSinEnviar: Int,
    val hayOtrasOperacionesSinEnviar: Boolean,
    val seriesRechazadas: Int,
    val comidasSinEnviar: Int = 0,
    val comidasRechazadas: Int = 0,
) {

    /** Series y comidas sin enviar: lo que cuentan Hoy y el cierre de sesión, cuya unidad es el registro (D-105). */
    val registrosSinEnviar: Int get() = seriesSinEnviar + comidasSinEnviar

    /** Series y comidas que el backend rechazó de forma definitiva, para el aviso de Hoy. */
    val registrosRechazados: Int get() = seriesRechazadas + comidasRechazadas

    /** Hay algo que todavía no salió del celular y se va a enviar solo (las rechazadas no se reenvían). */
    val hayPendientes: Boolean get() = seriesSinEnviar > 0 || hayOtrasOperacionesSinEnviar

    companion object {
        /** Nada pendiente ni rechazado. */
        val TODO_ENVIADO = EstadoDeEnvio(seriesSinEnviar = 0, hayOtrasOperacionesSinEnviar = false, seriesRechazadas = 0)
    }
}

/** Una cantidad de filas de la cola de salida del alumno, ya clasificada para [estadoDeEnvio]. */
data class ConteoEnCola(
    val operacion: OperacionEnCola,
    val rechazada: Boolean,
    val cantidad: Int,
)

/** Qué representa una fila de la cola de salida, para contar por serie y por comida. */
enum class OperacionEnCola {
    SERIE,

    /** Una comida registrada (D-105). */
    COMIDA,

    /** Iniciar o finalizar una sesión, el consentimiento o cualquier otra que no sea una serie ni una comida. */
    OTRA,
}
