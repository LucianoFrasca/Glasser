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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Botón primario: pastilla lima. [loading] reemplaza el texto por un spinner y deshabilita el
 * botón; es solo para acciones de red que no pueden hacerse sin conexión, como el login.
 */
@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val active = enabled && !loading
    val loadingDescription = stringResource(R.string.state_loading)
    val contentColor = if (enabled) MaterialTheme.colorScheme.onPrimary else colors.textDisabled

    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .then(
                if (active) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = GlassPill,
                        ambientColor = colors.limeGlow,
                        spotColor = colors.limeGlow,
                    )
                } else {
                    Modifier
                },
            )
            .clip(GlassPill)
            .background(if (enabled) MaterialTheme.colorScheme.primary else colors.disabledFill)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                if (loading) {
                    contentDescription = text
                    stateDescription = loadingDescription
                }
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
        } else {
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
}

/** Botón secundario compacto. Visual de 36 dp, área táctil de 48 dp. */
@Composable
fun GlassCompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .widthIn(min = 64.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .clip(GlassPill)
            .background(if (enabled) colors.compactButtonFill else colors.disabledFill)
            .then(if (enabled) Modifier.border(1.dp, colors.controlBorder, GlassPill) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) colors.textPrimary else colors.textDisabled,
            textAlign = TextAlign.Center,
        )
    }
}

enum class GlassTextButtonTone { Default, Accent }

/**
 * Botón de texto: sin relleno. [GlassTextButtonTone.Accent] lo pinta en lima. [icon] es un ícono decorativo antes
 * del texto: el texto ya dice qué hace el botón.
 */
@Composable
fun GlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: GlassTextButtonTone = GlassTextButtonTone.Default,
    showChevron: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = when {
        !enabled -> colors.textDisabled
        tone == GlassTextButtonTone.Accent -> MaterialTheme.colorScheme.primary
        else -> colors.textPrimary
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .glassFocusRing(focused, GlassPill, colors.focusRing)
            .clip(GlassPill)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                GlassIcon(icon = icon, tint = contentColor, size = 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
            if (showChevron) {
                Spacer(Modifier.width(4.dp))
                GlassIcon(icon = R.drawable.ic_chevron_right, tint = contentColor, size = 20.dp)
            }
        }
    }
}

@Preview(name = "Botones", widthDp = 360)
@Composable
private fun GlassButtonsPreview() {
    GlassPreviewSurface {
        GlassPrimaryButton(text = "iniciar entrenamiento", onClick = {}, icon = R.drawable.ic_plus)
        GlassPrimaryButton(text = "completar serie", onClick = {}, enabled = false)
        GlassPrimaryButton(text = "iniciar sesión", onClick = {}, loading = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassCompactButton(text = "cargar", onClick = {})
            GlassCompactButton(text = "cargar", onClick = {}, enabled = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextButton(text = "ver detalle", onClick = {}, showChevron = true)
            GlassTextButton(text = "finalizar entrenamiento", onClick = {}, tone = GlassTextButtonTone.Accent)
            GlassTextButton(text = "agregar", onClick = {}, tone = GlassTextButtonTone.Accent, icon = R.drawable.ic_plus)
            GlassTextButton(text = "omitir", onClick = {}, enabled = false)
        }
    }
}
