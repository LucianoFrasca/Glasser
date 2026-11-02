package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme

/** Lado mínimo de una miniatura: una celda más chica deja de ser un blanco táctil cómodo (progreso.md, 9). */
val LadoMinimoDeMiniatura = 96.dp

/**
 * Miniatura cuadrada de una foto de progreso: la imagen (Coil), la fecha en una franja negra al 60 % que sostiene el
 * contraste sobre cualquier foto, y una marca de estado de envío con ícono y texto cuando la foto no está subida.
 * [imagen] es lo que entiende Coil (un `File`, una ruta o una URI); con `null` se ve un fondo liso con el ícono de imagen, para una foto que
 * todavía no se descargó. [descripcion] ya trae la fecha y el estado para TalkBack: la imagen en sí no se describe
 * (no se describe el cuerpo de la persona). Es clickeable: [etiquetaDeAccion] es lo que anuncia TalkBack ("Abrir foto").
 */
@Composable
fun GlassPhotoThumb(
    imagen: Any?,
    fecha: String,
    descripcion: String,
    etiquetaDeAccion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    marca: String? = null,
    @DrawableRes iconoDeMarca: Int? = null,
) {
    val colors = GlasserTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = MaterialTheme.shapes.medium

    Box(
        modifier = modifier
            .heightIn(min = LadoMinimoDeMiniatura)
            .aspectRatio(1f)
            .glassFocusRing(focused, shape, colors.focusRing)
            .clip(shape)
            .background(colors.glassSmall)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClickLabel = etiquetaDeAccion,
                onClick = onClick,
            )
            .semantics { contentDescription = descripcion },
    ) {
        if (imagen != null) {
            // La descripción de la miniatura es la del contenedor: la imagen no aporta nada más.
            AsyncImage(
                model = imagen,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            // Una foto que todavía no se bajó: un fondo liso con el ícono de imagen, decorativo (la descripción es la del contenedor).
            GlassIcon(
                icon = R.drawable.ic_image,
                tint = colors.textSecondary,
                size = 32.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(colors.photoStrip)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clearAndSetSemantics { },
        ) {
            Text(
                text = fecha,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
            )
            if (marca != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (iconoDeMarca != null) {
                        GlassIcon(icon = iconoDeMarca, tint = colors.textPrimary, size = 12.dp)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(text = marca, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                }
            }
        }
    }
}

@Preview(name = "Miniaturas", widthDp = 360)
@Composable
private fun GlassPhotoThumbPreview() {
    GlassPreviewSurface {
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            GlassPhotoThumb(
                imagen = null,
                fecha = "30 oct",
                descripcion = "Foto del 30 de octubre de 2026",
                etiquetaDeAccion = "Abrir foto",
                onClick = {},
                modifier = Modifier.width(104.dp),
            )
            GlassPhotoThumb(
                imagen = null,
                fecha = "29 oct",
                descripcion = "Foto del 29 de octubre de 2026, sin enviar",
                etiquetaDeAccion = "Abrir foto",
                onClick = {},
                modifier = Modifier.width(104.dp),
                marca = "Sin enviar",
                iconoDeMarca = R.drawable.ic_arrow_up,
            )
        }
    }
}
