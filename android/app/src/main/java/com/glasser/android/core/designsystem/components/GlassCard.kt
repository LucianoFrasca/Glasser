package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme

enum class GlassCardVariant { Normal, Active, Completed, Pending, Small }

/**
 * Tarjeta de vidrio: relleno translúcido, borde de 1 dp y sombra. Sin blur real.
 * Si recibe [onClick] es un botón. El contenido de una tarjeta de estado tiene que incluir texto
 * o ícono que diga el estado: el color solo no alcanza.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    variant: GlassCardVariant = GlassCardVariant.Normal,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = GlasserTheme.colors
    val shape = if (variant == GlassCardVariant.Small) {
        MaterialTheme.shapes.medium
    } else {
        MaterialTheme.shapes.large
    }
    val fill = when (variant) {
        GlassCardVariant.Normal, GlassCardVariant.Completed -> colors.glassNormal
        GlassCardVariant.Active -> colors.glassActive
        GlassCardVariant.Pending -> colors.glassPending
        GlassCardVariant.Small -> colors.glassSmall
    }
    val border = when (variant) {
        GlassCardVariant.Normal -> colors.glassNormalBorder
        GlassCardVariant.Active -> colors.glassActiveBorder
        GlassCardVariant.Completed -> colors.glassCompletedBorder
        GlassCardVariant.Pending -> colors.glassPendingBorder
        GlassCardVariant.Small -> colors.glassSmallBorder
    }
    val stateText = when (variant) {
        GlassCardVariant.Active -> stringResource(R.string.state_in_progress)
        GlassCardVariant.Completed -> stringResource(R.string.state_completed)
        GlassCardVariant.Pending -> stringResource(R.string.state_pending)
        else -> null
    }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Column(
        modifier = modifier
            .glassFocusRing(focused && onClick != null, shape, colors.focusRing)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = colors.cardShadow,
                spotColor = colors.cardShadow,
            )
            .heightIn(min = if (variant == GlassCardVariant.Small) 48.dp else 0.dp)
            .background(fill, shape)
            .then(
                if (variant == GlassCardVariant.Completed) {
                    Modifier.background(colors.glassCompleted, shape)
                } else {
                    Modifier
                },
            )
            .border(1.dp, border, shape)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {
                if (stateText != null) stateDescription = stateText
            }
            .padding(16.dp),
        content = content,
    )
}

@Preview(name = "Tarjetas", widthDp = 360)
@Composable
private fun GlassCardPreview() {
    GlassPreviewSurface {
        GlassCardVariant.entries.forEach { variant ->
            GlassCard(modifier = Modifier.fillMaxWidth(), variant = variant) {
                Text(
                    text = variant.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = GlasserTheme.colors.textPrimary,
                )
                Text(
                    text = "Texto secundario",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlasserTheme.colors.textSecondary,
                )
            }
        }
        GlassCard(modifier = Modifier.fillMaxWidth(), onClick = {}) {
            Text(
                text = "Tarjeta tocable",
                style = MaterialTheme.typography.titleSmall,
                color = GlasserTheme.colors.textPrimary,
            )
        }
    }
}
