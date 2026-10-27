package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Anillo de foco para teclado, D-pad y TalkBack. Se dibuja por fuera de los límites del componente,
 * así que tiene que ir antes (más afuera) que cualquier `clip` o `shadow`.
 */
internal fun Modifier.glassFocusRing(
    visible: Boolean,
    shape: Shape,
    color: Color,
    gap: Dp = 2.dp,
    width: Dp = 2.dp,
): Modifier = if (!visible) {
    this
} else {
    drawWithContent {
        drawContent()
        val inflate = (gap + width / 2).toPx()
        val outline = shape.createOutline(
            size = Size(size.width + 2 * inflate, size.height + 2 * inflate),
            layoutDirection = layoutDirection,
            density = this,
        )
        translate(left = -inflate, top = -inflate) {
            drawOutline(outline = outline, color = color, style = Stroke(width = width.toPx()))
        }
    }
}

/** Ícono vectorial del sistema de diseño. Decorativo salvo que se pase [contentDescription]. */
@Composable
internal fun GlassIcon(
    @DrawableRes icon: Int,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * La densidad actual con la escala de fuente limitada a [maxFontScale]; sin tope, o si la fuente del
 * usuario no lo supera, es la misma densidad. Sirve para que una cifra no desborde su caja con la fuente
 * al 200 %.
 */
@Composable
internal fun densidadConTopeDeFuente(maxFontScale: Float?): Density {
    val density = LocalDensity.current
    return if (maxFontScale == null || density.fontScale <= maxFontScale) {
        density
    } else {
        Density(density = density.density, fontScale = maxFontScale)
    }
}
