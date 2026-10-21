package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Botón destructivo: pastilla con relleno `errorContainer`, texto `labelLarge` en `onErrorContainer`.
 * Comunica "esta acción es irreversible" sin usar texto rojo (que no alcanza contraste AA sobre el
 * fondo del sistema). Misma estructura de modificadores que [GlassPrimaryButton].
 *
 * No tiene estado `loading` propio: las acciones destructivas van dentro de un [GlassDialog] que
 * resuelve su propio estado de envío.
 *
 * Contraste verificado: #FFFFFF / #C4161C (errorContainer) = 6.04:1, supera AA.
 */
@Composable
fun GlassDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = if (enabled) MaterialTheme.colorScheme.onErrorContainer else colors.textDisabled

    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .clip(GlassPill)
            .background(if (enabled) MaterialTheme.colorScheme.errorContainer else colors.disabledFill)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                GlassIcon(icon = icon, tint = contentColor, size = 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(name = "Botón destructivo", widthDp = 360)
@Composable
private fun GlassDestructiveButtonPreview() {
    GlassPreviewSurface {
        GlassDestructiveButton(
            text = "dar de baja",
            onClick = {},
            icon = R.drawable.ic_trash,
        )
        GlassDestructiveButton(
            text = "dar de baja",
            onClick = {},
            enabled = false,
        )
    }
}
