package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme

enum class GlassStatusTone { Neutral, Positive, Info }

/** Chip informativo, no interactivo: "Pendiente", "Cargada", "Activa". */
@Composable
fun GlassStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    tone: GlassStatusTone = GlassStatusTone.Neutral,
    @DrawableRes icon: Int? = null,
) {
    val colors = GlasserTheme.colors
    val fill = when (tone) {
        GlassStatusTone.Neutral -> colors.chipNeutralFill
        GlassStatusTone.Positive -> colors.chipPositiveFill
        GlassStatusTone.Info -> colors.chipInfoFill
    }
    val border = when (tone) {
        GlassStatusTone.Neutral -> colors.chipNeutralBorder
        GlassStatusTone.Positive -> colors.chipPositiveBorder
        GlassStatusTone.Info -> colors.chipInfoBorder
    }
    val content = when (tone) {
        GlassStatusTone.Neutral -> colors.chipNeutralText
        GlassStatusTone.Positive -> colors.chipPositiveText
        GlassStatusTone.Info -> colors.chipInfoText
    }

    Row(
        modifier = modifier
            .heightIn(min = 26.dp)
            .background(fill, GlassPill)
            .border(1.dp, border, GlassPill)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            GlassIcon(icon = icon, tint = content, size = 16.dp)
            Spacer(Modifier.width(4.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = content)
    }
}

/**
 * Chip de selección. Seleccionado lleva relleno lima y tilde, para no depender solo del color.
 * Con [multiple] en false es un RadioButton de un grupo (usar `selectableGroup`); en true, un Checkbox.
 */
@Composable
fun GlassSelectionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    multiple: Boolean = false,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val fill = when {
        !enabled -> colors.disabledFill
        selected -> MaterialTheme.colorScheme.primary
        else -> colors.chipInfoFill
    }
    val contentColor = when {
        !enabled -> colors.textDisabled
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> colors.chipInfoText
    }
    val selection = if (multiple) {
        Modifier.toggleable(
            value = selected,
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    } else {
        Modifier.selectable(
            selected = selected,
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .clip(GlassPill)
            .background(fill)
            .then(
                if (!selected && enabled) {
                    Modifier.border(1.dp, colors.chipInfoBorder, GlassPill)
                } else {
                    Modifier
                },
            )
            .then(selection)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                GlassIcon(icon = R.drawable.ic_check, tint = contentColor, size = 18.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )
        }
    }
}

@Preview(name = "Chips", widthDp = 360)
@Composable
private fun GlassChipsPreview() {
    GlassPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassStatusChip(text = "Pendiente")
            GlassStatusChip(text = "Cargada", tone = GlassStatusTone.Positive, icon = R.drawable.ic_check)
            GlassStatusChip(text = "Activa", tone = GlassStatusTone.Info)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassSelectionChip(text = "Principiante", selected = false, onClick = {})
            GlassSelectionChip(text = "Intermedio", selected = true, onClick = {})
            GlassSelectionChip(text = "Avanzado", selected = false, onClick = {}, enabled = false)
        }
    }
}
