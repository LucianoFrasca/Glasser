package com.glasser.android.navigation

import kotlinx.serialization.Serializable

/**
 * Rutas tipadas del grafo de navegación raíz (Navigation Compose). Ninguna lleva datos del usuario
 * ni ids como argumento: una ruta se puede abrir con un Intent armado desde afuera, así que las
 * pantallas leen la sesión de la fuente local y nunca autorizan ni filtran con argumentos.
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
