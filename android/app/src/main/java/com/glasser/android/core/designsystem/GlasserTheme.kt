package com.glasser.android.core.designsystem

import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material.ripple.RippleAlpha

internal val LocalGlassColors = staticCompositionLocalOf { GlassColors.Default }
internal val LocalGlassTypography = staticCompositionLocalOf { GlassTypography.Default }

/** Acceso a los tokens extendidos: `GlasserTheme.colors.textSecondary`. */
object GlasserTheme {
    val colors: GlassColors
        @Composable @ReadOnlyComposable get() = LocalGlassColors.current

    val typography: GlassTypography
        @Composable @ReadOnlyComposable get() = LocalGlassTypography.current
}

private val PressedRipple = RippleConfiguration(
    color = GlassPalette.White,
    rippleAlpha = RippleAlpha(
        draggedAlpha = 0.16f,
        focusedAlpha = 0.16f,
        hoveredAlpha = 0.16f,
        pressedAlpha = 0.16f,
    ),
)

/**
 * Tema único de Glasser: oscuro, sin color dinámico. Material 3 de base más los tokens
 * extendidos de [GlassColors] y [GlassTypography].
 */
@Composable
fun GlasserTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalGlassColors provides GlassColors.Default,
        LocalGlassTypography provides GlassTypography.Default,
        LocalRippleConfiguration provides PressedRipple,
    ) {
        MaterialTheme(
            colorScheme = GlassDarkColorScheme,
            typography = GlassMaterialTypography,
            shapes = GlassShapes,
            content = content,
        )
    }
}
