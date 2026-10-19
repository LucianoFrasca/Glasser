package com.glasser.android.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.glasser.android.R

/** Inter empaquetada (subset latino), pesos 400, 500, 600 y 700. */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** -1,5 % solo desde 24 sp: en tamaños chicos achica la legibilidad. */
private val TightTracking = (-0.015).em

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: TextUnit = 0.sp,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

/** Estilos que Material 3 no tiene: cifras grandes, con números tabulares. */
@Immutable
data class GlassTypography(
    val numeralDisplay: TextStyle,
    val numeralLarge: TextStyle,
    val numeralMedium: TextStyle,
) {
    companion object {
        val Default = GlassTypography(
            numeralDisplay = style(72, 76, FontWeight.Bold, TightTracking, tabular = true),
            numeralLarge = style(32, 36, FontWeight.Bold, TightTracking, tabular = true),
            numeralMedium = style(24, 28, FontWeight.Bold, TightTracking, tabular = true),
        )
    }
}

private val MaterialDefaults = Typography()

internal val GlassMaterialTypography = Typography(
    displayLarge = MaterialDefaults.displayLarge.copy(fontFamily = InterFontFamily),
    displayMedium = MaterialDefaults.displayMedium.copy(fontFamily = InterFontFamily),
    displaySmall = MaterialDefaults.displaySmall.copy(fontFamily = InterFontFamily),
    headlineLarge = style(30, 32, FontWeight.Bold, TightTracking),
    headlineMedium = style(28, 29, FontWeight.Bold, TightTracking),
    headlineSmall = style(24, 26, FontWeight.Bold, TightTracking),
    titleLarge = style(20, 26, FontWeight.Bold),
    titleMedium = style(16, 22, FontWeight.Bold),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(15, 22, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(16, 20, FontWeight.Bold),
    labelMedium = style(14, 20, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.SemiBold),
)
