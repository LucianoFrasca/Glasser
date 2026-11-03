package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.engagement.ui.RachaUiState
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import java.time.LocalTime

/** Qué muestran Hoy y Entrenar de la rutina del alumno (docs/diseno/entrenamiento.md 3.6 y 4.6). */
sealed interface EstadoRutinaAlumno {

    /**
     * Room todavía no respondió. Las pantallas no dibujan nada (ni spinner ni indicador): con rutina en
     * el celular la primera respuesta llega en milisegundos y cualquier cosa que se pinte antes sería
     * un destello de una pantalla falsa (3.6).
     */
    data object Inicializando : EstadoRutinaAlumno

    /** Room ya respondió que no hay rutina y todavía no terminó el primer intento de descargarla. */
    data object Cargando : EstadoRutinaAlumno

    /**
     * Hay una rutina en Room. Se pinta al instante y se refresca en silencio. [posicionDiaSugerido] es la
     * posición del día que toca (desde 0): sin historial, el Día 1.
     */
    data class ConRutina(val rutina: Rutina, val posicionDiaSugerido: Int = 0) : EstadoRutinaAlumno {

        val diaSugerido: DiaDeRutina get() = rutina.dias[posicionDiaSugerido]
    }

    /** El servidor respondió que el coach todavía no le asignó una rutina (D-40). No es un error. */
    data object SinRutina : EstadoRutinaAlumno

    /** Nunca bajó la rutina y no hay conexión. */
    data object NuncaDescargadaSinConexion : EstadoRutinaAlumno

    /** Nunca bajó la rutina y la descarga falló (servidor, tiempo de espera o cuenta no disponible). */
    data object ErrorDeDescarga : EstadoRutinaAlumno
}

/**
 * La sesión de entrenamiento en curso, tal como la muestran Hoy y Entrenar (spec 3.4 y 4.6). Manda la
 * copia del día que guardó la sesión: [versionRutina] puede ser distinta de la vigente.
 *
 * @property posicionDelDia posición del día en esa versión, desde 0.
 * @property seriesHechas series registradas en la sesión, también las pendientes o rechazadas.
 * @property seriesTotales series planificadas en la copia del día.
 * @property horaDeInicio hora local de inicio, para "Empezaste a las 18:32".
 */
data class EntrenamientoEnCurso(
    val id: String,
    val versionRutina: Int,
    val posicionDelDia: Int,
    val nombreDelDia: String,
    val seriesHechas: Int,
    val seriesTotales: Int,
    val horaDeInicio: LocalTime,
)

/**
 * Estado compartido por Hoy y Entrenar.
 *
 * @property nombre nombre de pila del alumno, `null` mientras no llega la sesión.
 * @property sinConexion el último intento de sincronizar falló por falta de red.
 * @property revisando hay una nueva descarga en curso pedida por el alumno ("Volver a revisar",
 * "Reintentar"): el botón pasa a mostrar un spinner y no se puede tocar, sin cambiar lo que se ve.
 * @property envio lo que el alumno guardó y todavía no llegó al servidor, por serie, y las series que el
 * servidor rechazó. Cuenta todo, también lo que la cola retiene para deshacer: es lo que usa el diálogo de
 * cierre de sesión. La fila de Hoy usa [indicadorDeEnvio].
 * @property pendienteVisible ya pasó el retraso para mostrar la fila de "sin enviar" (spec 0.5).
 * @property confirmandoCierre el diálogo de "¿Cerrar sesión?" está abierto.
 * @property cierreSinConexion el celular no tenía conexión cuando se abrió el diálogo (D-64): decide el
 * párrafo "Estás sin conexión...". No sale de [sinConexion], que puede estar vencido.
 * @property cerrandoSesion el cierre ya se pidió; evita pedirlo dos veces.
 * @property entrenamiento la sesión en curso, si hay una. Hoy ofrece "Continuar" y Entrenar deshabilita
 * los "Empezá" de los demás días.
 * @property racha la tarjeta de racha de Hoy (engagement.md 6.1); nunca bloquea el resto de la pantalla.
 * @property empezando se está creando una sesión: los "Empezá" no se pueden volver a tocar.
 */
data class InicioAlumnoUiState(
    val nombre: String? = null,
    val rutina: EstadoRutinaAlumno = EstadoRutinaAlumno.Inicializando,
    val sinConexion: Boolean = false,
    val revisando: Boolean = false,
    val envio: EstadoDeEnvio = EstadoDeEnvio.TODO_ENVIADO,
    val pendienteVisible: Boolean = false,
    val confirmandoCierre: Boolean = false,
    val cierreSinConexion: Boolean = false,
    val cerrandoSesion: Boolean = false,
    val entrenamiento: EntrenamientoEnCurso? = null,
    val empezando: Boolean = false,
    val racha: RachaUiState = RachaUiState.Cargando,
) {

    /**
     * Lo que muestra la fila de sincronización de Hoy: [envio] sin lo pendiente mientras no pasó el retraso
     * para que con señal no parpadee. Los registros rechazados se ven siempre.
     */
    val indicadorDeEnvio: EstadoDeEnvio
        get() = if (pendienteVisible) {
            envio
        } else {
            envio.copy(seriesSinEnviar = 0, comidasSinEnviar = 0, hayOtrasOperacionesSinEnviar = false)
        }

    /**
     * Posición del día de la rutina vigente que se marca "En curso" (spec 4.6): solo si la sesión es de la
     * misma versión de la rutina y el día existe. Si la versión difiere, ningún día se marca.
     */
    val posicionDelDiaEnCurso: Int?
        get() {
            val conRutina = rutina as? EstadoRutinaAlumno.ConRutina ?: return null
            val enCurso = entrenamiento ?: return null
            return enCurso.posicionDelDia.takeIf {
                enCurso.versionRutina == conRutina.rutina.version && it in conRutina.rutina.dias.indices
            }
        }
}
