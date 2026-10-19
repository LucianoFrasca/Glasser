package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Botón de ícono circular. Visual de 40 dp (32 dp en [compact]), área táctil de 48 dp.
 * [contentDescription] es obligatorio y no puede estar vacío: TalkBack lo lee como nombre del botón.
 */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    require(contentDescription.isNotBlank()) { "GlassIconButton necesita un contentDescription con sentido" }
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = if (enabled) colors.textPrimary else colors.textDisabled

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(if (compact) 32.dp else 40.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .clip(GlassPill)
            .background(if (enabled) colors.iconButtonFill else colors.disabledFill)
            .then(if (enabled) Modifier.border(1.dp, colors.iconButtonBorder, GlassPill) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        GlassIcon(icon = icon, tint = contentColor, size = if (compact) 20.dp else 24.dp)
    }
}

@Preview(name = "Botón ícono", widthDp = 360)
@Composable
private fun GlassIconButtonPreview() {
    GlassPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton(icon = R.drawable.ic_close, contentDescription = "Cerrar", onClick = {})
            GlassIconButton(icon = R.drawable.ic_close, contentDescription = "Cerrar", onClick = {}, compact = true)
            GlassIconButton(icon = R.drawable.ic_close, contentDescription = "Cerrar", onClick = {}, enabled = false)
        }
    }
}
