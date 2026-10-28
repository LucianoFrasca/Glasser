package com.glasser.android.navigation

import kotlinx.serialization.Serializable

/**
 * Rutas tipadas del grafo de navegación raíz (Navigation Compose). Ninguna lleva datos del usuario como
 * argumento: una ruta se puede abrir con un Intent armado desde afuera, así que las pantallas leen la
 * sesión de la fuente local y nunca autorizan ni filtran con argumentos. Las del entrenamiento
 * ([AlumnoSesion], [AlumnoRegistrarSerie], [AlumnoRegistrarExtra], [AlumnoSelectorEjercicio],
 * [AlumnoCronometro] y [AlumnoResumen]) llevan ids de la sesión como argumento y son la excepción: el
 * repositorio los resuelve siempre contra el alumno de la sesión actual y, si no son suyos, responde como si no
 * existieran.
 */
@Serializable
internal object Splash

@Serializable
internal object Login

@Serializable
internal object PostLogin

/** Punto de entrada a la galería del sistema de diseño, solo alcanzable en builds de debug. */
@Serializable
internal object DesignSystemGalleryDebug

// Rutas de la feature alumnos (parte 6)
@Serializable
internal object ListadoAlumnos

@Serializable
internal object AltaAlumno

@Serializable
internal object ConfirmacionAlta

@Serializable
internal object DetalleAlumno

@Serializable
internal object Consentimiento

// Rutas de la feature rutinas (parte 8a): constructor del coach. RutinaGraph agrupa las pantallas
// A a D para que compartan el borrador (un ViewModel por grafo) y se descarte al salir del grafo.
@Serializable
internal object RutinaGraph

/** Pantalla A: lista de días de la rutina. */
@Serializable
internal object RutinaDias

/** Pantalla B: ejercicios de un día. */
@Serializable
internal object RutinaDia

/** Pantalla C: selector de ejercicios del catálogo. */
@Serializable
internal object RutinaSelector

/** Pantalla D: parámetros de un ejercicio. */
@Serializable
internal object RutinaParametros

// Rutas del alumno (parte 10a). AlumnoGraph agrupa Hoy y Entrenar, los dos destinos de la barra
// inferior, para que compartan el ViewModel de la rutina.
@Serializable
internal object AlumnoGraph

/** Pantalla principal del alumno: a la que lleva el consentimiento. */
@Serializable
internal object AlumnoHoy

/** Los días de la rutina del alumno. */
@Serializable
internal object AlumnoEntrenar

/** Nombres de los argumentos de las rutas del entrenamiento: son los de las propiedades de [AlumnoSesion], [AlumnoRegistrarSerie], [AlumnoCronometro] y [AlumnoResumen]. */
internal const val ARGUMENTO_ENTRENAMIENTO_ID = "entrenamientoId"
internal const val ARGUMENTO_EJERCICIO_RUTINA_ID = "ejercicioRutinaId"

/** Los ejercicios del día de una sesión de entrenamiento (parte 10b). Va fuera de la barra inferior. */
@Serializable
internal data class AlumnoSesion(val entrenamientoId: String)

/**
 * Registrar la próxima serie de un ejercicio de la sesión: planificado, reemplazo o extra que ya tiene series.
 * [ejercicioRutinaId] es el id del ejercicio dentro de la sesión (`EjercicioEnSesion.id`). Va fuera de la barra
 * inferior.
 */
@Serializable
internal data class AlumnoRegistrarSerie(val entrenamientoId: String, val ejercicioRutinaId: String)

/** El resumen del entrenamiento recién finalizado. Va fuera de la barra inferior y reemplaza a la sesión en la pila. */
@Serializable
internal data class AlumnoResumen(val entrenamientoId: String)

/** El cronómetro de descanso de la sesión [entrenamientoId] (parte 10c). Va fuera de la barra inferior, sobre la sesión. */
@Serializable
internal data class AlumnoCronometro(val entrenamientoId: String)

/** Nombre del argumento de [AlumnoRegistrarExtra]: el ejercicio del catálogo que se va a sumar como extra. */
internal const val ARGUMENTO_EJERCICIO_ID = "ejercicioId"

/**
 * El selector de ejercicios del alumno (parte 10d). Con [ejercicioRutinaId] cambia ese ejercicio planificado por
 * otro del catálogo; sin él, suma un ejercicio extra a la sesión [entrenamientoId]. Va fuera de la barra inferior,
 * sobre la sesión.
 */
@Serializable
internal data class AlumnoSelectorEjercicio(val entrenamientoId: String, val ejercicioRutinaId: String? = null)

/**
 * Registrar la primera serie de un ejercicio extra que todavía no existe en la sesión: se crea al guardar esa
 * serie (parte 10d). [ejercicioId] es del catálogo. Las series siguientes del extra se registran con
 * [AlumnoRegistrarSerie], que lleva el id del extra.
 */
@Serializable
internal data class AlumnoRegistrarExtra(val entrenamientoId: String, val ejercicioId: String)
