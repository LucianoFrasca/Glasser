package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina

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

    /** Hay una rutina en Room. Se pinta al instante y se refresca en silencio. */
    data class ConRutina(val rutina: Rutina) : EstadoRutinaAlumno {

        /**
         * Posición del día que toca. Todavía no hay historial de entrenamientos (parte 10b), y la
         * regla de la spec sin historial es empezar por el Día 1.
         */
        val posicionDiaSugerido: Int = 0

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
 * Estado compartido por Hoy y Entrenar.
 *
 * @property nombre nombre de pila del alumno, `null` mientras no llega la sesión.
 * @property sinConexion el último intento de sincronizar falló por falta de red.
 * @property revisando hay una nueva descarga en curso pedida por el alumno ("Volver a revisar",
 * "Reintentar"): el botón pasa a mostrar un spinner y no se puede tocar, sin cambiar lo que se ve.
 * @property registros lo que el alumno guardó y todavía no llegó al servidor.
 * @property confirmandoCierre el diálogo de "¿Cerrar sesión?" está abierto.
 * @property cierreSinConexion el celular no tenía conexión cuando se abrió el diálogo (D-62): decide el
 * párrafo "Estás sin conexión...". No sale de [sinConexion], que puede estar vencido.
 * @property cerrandoSesion el cierre ya se pidió; evita pedirlo dos veces.
 */
data class InicioAlumnoUiState(
    val nombre: String? = null,
    val rutina: EstadoRutinaAlumno = EstadoRutinaAlumno.Inicializando,
    val sinConexion: Boolean = false,
    val revisando: Boolean = false,
    val registros: RegistrosSinSincronizar = RegistrosSinSincronizar.NINGUNO,
    val confirmandoCierre: Boolean = false,
    val cierreSinConexion: Boolean = false,
    val cerrandoSesion: Boolean = false,
)
