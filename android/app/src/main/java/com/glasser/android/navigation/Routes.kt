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

/** Pantalla principal del alumno — stub hasta la parte 10. */
@Serializable
internal object AlumnoHoy
