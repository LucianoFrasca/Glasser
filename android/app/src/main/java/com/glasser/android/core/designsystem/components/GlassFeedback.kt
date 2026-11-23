package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Único lugar donde se escribe un mensaje de error: relleno `errorContainer` con texto blanco e
 * ícono de aviso. Un rojo fuerte no llega a 4,5:1 como texto sobre el violeta, así que nunca se
 * escribe texto en el color `error`. [compact] es la variante que va debajo de un campo.
 * Con [assertive] el aviso interrumpe a TalkBack (un error que aparece mientras se tipea); por defecto es `Polite`.
 * [icon] es decorativo; cambia el de aviso por otro cuando el motivo lo pide (por ejemplo, sin conexión).
 */
@Composable
fun GlassErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    assertive: Boolean = false,
    @DrawableRes icon: Int = R.drawable.ic_alert,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(scheme.errorContainer, MaterialTheme.shapes.small)
            .heightIn(min = if (compact) 32.dp else 40.dp)
            .padding(if (compact) 8.dp else 12.dp)
            .semantics(mergeDescendants = true) {
                liveRegion = if (assertive) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorativo: el texto ya dice el error.
        GlassIcon(icon = icon, tint = scheme.onErrorContainer, size = 20.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = message,
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = scheme.onErrorContainer,
        )
    }
}

/**
 * Barra de progreso de 0 a 1 con extremos redondeados. Una pista vacía es "sin datos".
 * [stateDescription] lo arma quien la usa ("1 de 4 comidas cargadas") para TalkBack; con `null` la barra es
 * decorativa y no entra al árbol de accesibilidad (el dato ya está en un texto cercano). [color] es el relleno:
 * lima por defecto; las barras de macros usan los tokens `macro*` (nutrición, spec 2).
 */
@Composable
fun GlassProgressBar(
    progress: Float,
    stateDescription: String?,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(GlassPill)
            .background(GlasserTheme.colors.progressTrack)
            .then(
                if (stateDescription == null) {
                    Modifier.clearAndSetSemantics {}
                } else {
                    Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                        this.stateDescription = stateDescription
                    }
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(color, GlassPill),
        )
    }
}

@Preview(name = "Error y progreso", widthDp = 360)
@Composable
private fun GlassFeedbackPreview() {
    GlassPreviewSurface {
        GlassErrorBanner(message = "No pudimos guardar. Probá de nuevo.")
        GlassErrorBanner(message = "Ingresá un número válido", compact = true)
        GlassProgressBar(progress = 0.25f, stateDescription = "1 de 4 comidas cargadas")
        GlassProgressBar(progress = 0f, stateDescription = "Sin comidas cargadas", height = 7.dp)
    }
}
