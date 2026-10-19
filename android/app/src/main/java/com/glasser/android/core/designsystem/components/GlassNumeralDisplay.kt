package com.glasser.android.core.designsystem.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import com.glasser.android.core.designsystem.GlasserTheme

private const val MaxDisplayFontScale = 1.3f

/**
 * Cifra de 72 sp (cronómetro de descanso). Ya es muy grande, así que respeta la fuente del sistema
 * solo hasta 1,3x: una sola línea, sin cortar.
 */
@Composable
fun GlassNumeralDisplay(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = GlasserTheme.colors.textPrimary,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = density.density,
            fontScale = density.fontScale.coerceAtMost(MaxDisplayFontScale),
        ),
    ) {
        Text(
            text = text,
            style = GlasserTheme.typography.numeralDisplay,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = modifier,
        )
    }
}

@Preview(name = "Cifra grande", widthDp = 360)
@Composable
private fun GlassNumeralDisplayPreview() {
    GlassPreviewSurface { GlassNumeralDisplay(text = "01:30") }
}
