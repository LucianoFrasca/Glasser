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
