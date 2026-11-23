package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme

/** Un destino de [GlassBottomNav]: la etiqueta visible y su ícono (Lucide, 24 dp). */
data class GlassNavDestination(
    val label: String,
    @DrawableRes val icon: Int,
)

/**
 * Navegación inferior de la app del alumno. Recibe la lista de destinos y calcula "pestaña {i} de {n}"
 * para TalkBack, así que no cambia cuando se suman destinos (sistema de diseño, 5.14). El destino
 * activo se distingue por ícono y etiqueta en lima, etiqueta en Bold y una raya lima de 3 dp arriba:
 * no depende solo del color. Cada destino reparte el ancho (`weight(1f)`), mide 56 dp como mínimo y
 * crece con la fuente. El relleno se extiende detrás de la barra de navegación del sistema.
 */
@Composable
fun GlassBottomNav(
    destinations: List<GlassNavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasserTheme.colors
    val systemBarInset = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                // El contenedor de la pantalla ya reserva el inset del sistema debajo de la barra: se
                // pinta el relleno también ahí para que no quede un hueco con el degradé.
                drawRect(colors.navFill, size = Size(size.width, size.height + systemBarInset))
                drawRect(colors.navBorder, size = Size(size.width, 1.dp.toPx()))
            }
            .heightIn(min = 78.dp)
            .height(IntrinsicSize.Min)
            .selectableGroup(),
    ) {
        destinations.forEachIndexed { index, destination ->
            GlassNavItem(
                destination = destination,
                selected = index == selectedIndex,
                description = stringResource(
                    R.string.nav_tab_description,
                    destination.label,
                    index + 1,
                    destinations.size,
                ),
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GlassNavItem(
    destination: GlassNavDestination,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else colors.textTertiary

    Box(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 56.dp)
            .glassFocusRing(focused, MaterialTheme.shapes.small, colors.focusRing)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(32.dp)
                    .height(3.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp),
                    ),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassIcon(icon = destination.icon, tint = contentColor, size = 24.dp)
            Spacer(Modifier.height(4.dp))
            // La etiqueta crece hasta 1,3 veces y no más: a 200 % y 320 dp "Nutrición" no entra en un tercio del ancho y
            // quedaría cortada. La pestaña conserva su nombre completo para TalkBack (contentDescription).
            CompositionLocalProvider(LocalDensity provides densidadConTopeDeFuente(TOPE_DE_ESCALA_DE_LA_ETIQUETA)) {
                Text(
                    text = destination.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(name = "Navegación inferior", widthDp = 360)
@Composable
private fun GlassBottomNavPreview() {
    val destinations = listOf(
        GlassNavDestination(label = stringResource(R.string.alumno_nav_hoy), icon = R.drawable.ic_house),
        GlassNavDestination(label = stringResource(R.string.alumno_nav_entrenar), icon = R.drawable.ic_dumbbell),
    )
    GlassPreviewSurface {
        GlassBottomNav(destinations = destinations, selectedIndex = 0, onSelect = {})
        GlassBottomNav(destinations = destinations, selectedIndex = 1, onSelect = {})
    }
}

/** Escala de fuente más grande que alcanza la etiqueta de una pestaña de la barra inferior. */
private const val TOPE_DE_ESCALA_DE_LA_ETIQUETA = 1.3f
