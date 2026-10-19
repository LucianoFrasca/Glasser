package com.glasser.android.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val GlassShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Pastilla: botones, chips, barra de progreso e ícono circular. */
val GlassPill = RoundedCornerShape(percent = 50)

/** Espaciado en múltiplos de 4 dp y medidas de pantalla. */
object GlassSpacing {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val l: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp

    /** Área táctil mínima de todo elemento interactivo. */
    val MinTouchTarget: Dp = 48.dp

    /** Margen lateral de pantalla (24 dp desde [WideBreakpoint]). */
    val ScreenMargin: Dp = 20.dp
    val ScreenMarginWide: Dp = 24.dp
    val WideBreakpoint: Dp = 600.dp
    val MaxContentWidth: Dp = 560.dp
}
