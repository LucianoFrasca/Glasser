package com.glasser.android.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Colores base de la marca. Todo lo demás se deriva de acá (con alfa) o del esquema de Material. */
internal object GlassPalette {
    val Lime = Color(0xFFA8F02A)
    val Violet = Color(0xFF9E70FF)
    val VioletLight = Color(0xFFDED2FF)
    val Ink = Color(0xFF020050)
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    val Lavender = Color(0xFFC9C7E6)
    val LavenderSoft = Color(0xFFB3B0DA)
    val LavenderMuted = Color(0xFF9E9BC7)
    val Glass = Color(0xFF080347)
    val GlassDeep = Color(0xFF080342)
    val Nav = Color(0xFF050237)
    val Paper = Color(0xFFF1EFEC)
    val PaperText = Color(0xFF1B1840)
    val PaperHint = Color(0xFF5C5880)
    val Error = Color(0xFFFF5449)
    val ErrorContainer = Color(0xFFC4161C)
}

/**
 * Degradé de fondo. Vertical, fijo a la ventana. El tope de [Default] (#6B25CF) es más oscuro que
 * el del Figma para que `textSecondary` llegue a AA sobre el degradé pelado.
 */
enum class GlassGradient(internal val stops: List<Pair<Float, Color>>) {
    Default(
        listOf(
            0.00f to Color(0xFF6B25CF),
            0.38f to Color(0xFF4214B8),
            0.70f to Color(0xFF0C076D),
            1.00f to Color(0xFF01002A),
        ),
    ),
    Training(
        listOf(
            0.00f to Color(0xFF5320BE),
            0.36f to Color(0xFF18045E),
            0.64f to Color(0xFF0B0344),
            1.00f to Color(0xFF030027),
        ),
    ),
    ;

    /** Color del tope: el peor caso de contraste para lo que se apoya sobre el degradé pelado. */
    val topColor: Color get() = stops.first().second

    fun brush(): Brush = Brush.verticalGradient(colorStops = stops.toTypedArray())
}

internal val GlassDarkColorScheme: ColorScheme = darkColorScheme(
    primary = GlassPalette.Lime,
    onPrimary = GlassPalette.Ink,
    primaryContainer = Color(0xFF2F4A0B),
    onPrimaryContainer = Color(0xFFD4FA8E),
    inversePrimary = Color(0xFF4A6A00),
    secondary = GlassPalette.Violet,
    onSecondary = GlassPalette.Ink,
    secondaryContainer = GlassPalette.Violet.copy(alpha = 0.15f),
    onSecondaryContainer = GlassPalette.VioletLight,
    tertiary = GlassPalette.Violet,
    onTertiary = GlassPalette.Ink,
    tertiaryContainer = GlassPalette.Violet.copy(alpha = 0.15f),
    onTertiaryContainer = GlassPalette.VioletLight,
    background = Color(0xFF0C076D),
    onBackground = GlassPalette.White,
    surface = Color(0xFF12065C),
    onSurface = GlassPalette.White,
    surfaceVariant = Color(0xFF2A1A8C),
    onSurfaceVariant = GlassPalette.Lavender,
    surfaceTint = GlassPalette.Lime,
    inverseSurface = GlassPalette.Paper,
    inverseOnSurface = GlassPalette.PaperText,
    error = GlassPalette.Error,
    onError = Color(0xFF410002),
    errorContainer = GlassPalette.ErrorContainer,
    onErrorContainer = GlassPalette.White,
    outline = GlassPalette.White.copy(alpha = 0.55f),
    outlineVariant = GlassPalette.White.copy(alpha = 0.22f),
    scrim = GlassPalette.Black.copy(alpha = 0.60f),
    surfaceBright = Color(0xFF2A1A8C),
    surfaceDim = Color(0xFF12065C),
    surfaceContainerLowest = Color(0xFF12065C),
    surfaceContainerLow = Color(0xFF12065C),
    surfaceContainer = Color(0xFF12065C),
    surfaceContainerHigh = Color(0xFF2A1A8C),
    surfaceContainerHighest = Color(0xFF2A1A8C),
)

/**
 * Tokens que Material 3 no tiene. Los translúcidos son alfas sobre lo que haya debajo; el efecto
 * compuesto sobre el peor caso está verificado en `ContrastTest`.
 */
@Immutable
data class GlassColors(
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val glassNormal: Color,
    val glassNormalBorder: Color,
    val glassActive: Color,
    val glassActiveBorder: Color,
    val glassCompleted: Color,
    val glassCompletedBorder: Color,
    val glassPending: Color,
    val glassPendingBorder: Color,
    val glassSmall: Color,
    val glassSmallBorder: Color,
    val controlFill: Color,
    val controlBorder: Color,
    val compactButtonFill: Color,
    val iconButtonFill: Color,
    val iconButtonBorder: Color,
    val stepperCenterFill: Color,
    val disabledFill: Color,
    val fieldFill: Color,
    val formFieldFill: Color,
    val formFieldText: Color,
    val formFieldHint: Color,
    val chipNeutralFill: Color,
    val chipNeutralBorder: Color,
    val chipNeutralText: Color,
    val chipPositiveFill: Color,
    val chipPositiveBorder: Color,
    val chipPositiveText: Color,
    val chipInfoFill: Color,
    val chipInfoBorder: Color,
    val chipInfoText: Color,
    val macroProtein: Color,
    val macroCarbs: Color,
    val macroFat: Color,
    val progressTrack: Color,
    val navFill: Color,
    val navBorder: Color,
    val limeGlow: Color,
    val focusRing: Color,
    val cardShadow: Color,
    val photoStrip: Color,
    val cameraScrim: Color,
) {
    companion object {
        val Default = GlassColors(
            textPrimary = GlassPalette.White,
            textSecondary = GlassPalette.Lavender,
            textTertiary = GlassPalette.LavenderSoft,
            textDisabled = GlassPalette.LavenderMuted,
            glassNormal = GlassPalette.Glass.copy(alpha = 0.42f),
            glassNormalBorder = GlassPalette.White.copy(alpha = 0.22f),
            glassActive = GlassPalette.GlassDeep.copy(alpha = 0.91f),
            glassActiveBorder = GlassPalette.Lime.copy(alpha = 0.44f),
            glassCompleted = GlassPalette.Lime.copy(alpha = 0.14f),
            glassCompletedBorder = GlassPalette.Lime.copy(alpha = 0.44f),
            glassPending = GlassPalette.Glass.copy(alpha = 0.44f),
            glassPendingBorder = GlassPalette.White.copy(alpha = 0.14f),
            glassSmall = GlassPalette.White.copy(alpha = 0.08f),
            glassSmallBorder = GlassPalette.White.copy(alpha = 0.14f),
            controlFill = GlassPalette.White.copy(alpha = 0.09f),
            controlBorder = GlassPalette.White.copy(alpha = 0.22f),
            compactButtonFill = GlassPalette.White.copy(alpha = 0.12f),
            iconButtonFill = GlassPalette.White.copy(alpha = 0.10f),
            iconButtonBorder = GlassPalette.White.copy(alpha = 0.24f),
            stepperCenterFill = GlassPalette.White.copy(alpha = 0.06f),
            disabledFill = GlassPalette.White.copy(alpha = 0.08f),
            fieldFill = GlassPalette.White.copy(alpha = 0.08f),
            formFieldFill = GlassPalette.Paper,
            formFieldText = GlassPalette.PaperText,
            formFieldHint = GlassPalette.PaperHint,
            chipNeutralFill = GlassPalette.White.copy(alpha = 0.09f),
            chipNeutralBorder = GlassPalette.White.copy(alpha = 0.18f),
            chipNeutralText = GlassPalette.Lavender,
            chipPositiveFill = GlassPalette.Lime.copy(alpha = 0.15f),
            chipPositiveBorder = GlassPalette.Lime.copy(alpha = 0.40f),
            chipPositiveText = GlassPalette.Lime,
            chipInfoFill = GlassPalette.Violet.copy(alpha = 0.15f),
            chipInfoBorder = GlassPalette.Violet.copy(alpha = 0.40f),
            chipInfoText = GlassPalette.VioletLight,
            macroProtein = GlassPalette.Lime,
            macroCarbs = GlassPalette.Violet,
            macroFat = GlassPalette.White.copy(alpha = 0.80f),
            progressTrack = GlassPalette.White.copy(alpha = 0.12f),
            navFill = GlassPalette.Nav.copy(alpha = 0.91f),
            navBorder = GlassPalette.White.copy(alpha = 0.15f),
            limeGlow = GlassPalette.Lime.copy(alpha = 0.24f),
            focusRing = GlassPalette.White,
            cardShadow = GlassPalette.Black.copy(alpha = 0.20f),
            photoStrip = GlassPalette.Black.copy(alpha = 0.60f),
            cameraScrim = GlassPalette.Black.copy(alpha = 0.50f),
        )
    }
}
