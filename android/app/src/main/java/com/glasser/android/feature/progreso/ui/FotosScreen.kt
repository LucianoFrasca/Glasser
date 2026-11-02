package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPreviewSurface
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import java.time.Instant
import java.time.LocalDate

/**
 * "Ver todas" las fotos de progreso (docs/diseno/progreso.md 4.4): la grilla completa, de la más reciente a la más vieja.
 * [onAbrirFoto] abre la foto ampliada.
 */
@Composable
fun FotosScreen(
    onAtras: () -> Unit,
    onAbrirFoto: (fotoId: String) -> Unit,
    viewModel: FotosViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    FotosContent(fotos = state.fotos, onAtras = onAtras, onAbrirFoto = onAbrirFoto)
}

@Composable
fun FotosContent(
    fotos: List<FotoDeProgreso>?,
    onAtras: () -> Unit,
    onAbrirFoto: (fotoId: String) -> Unit,
) {
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.progreso_fotos_pantalla_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.progreso_volver_cd),
                        onClick = onAtras,
                    )
                },
            )
        },
        scrollable = false,
    ) {
        // Mientras Room no responde no se dibuja nada.
        if (fotos == null) return@GlassScreen
        if (fotos.isEmpty()) {
            Text(
                text = stringResource(R.string.progreso_sin_fotos),
                style = MaterialTheme.typography.bodyLarge,
                color = GlasserTheme.colors.textSecondary,
                modifier = Modifier.padding(vertical = GlassSpacing.l),
            )
            return@GlassScreen
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columnas = columnasDeLaGrilla(maxWidth, LocalDensity.current.fontScale)
            LazyVerticalGrid(
                columns = GridCells.Fixed(columnas),
                horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(fotos, key = { it.id }) { foto -> MiniaturaDeFoto(foto, onClick = { onAbrirFoto(foto.id) }) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(R.string.progreso_aviso_salud),
                        style = MaterialTheme.typography.bodySmall,
                        color = GlasserTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = GlassSpacing.m),
                    )
                }
            }
        }
    }
}

@Preview(name = "Todas las fotos", widthDp = 360, heightDp = 640)
@Composable
private fun FotosPreview() {
    GlassPreviewSurface {
        val hoy = LocalDate.of(2026, 10, 30)
        FotosContent(
            fotos = (0L until 8L).map {
                FotoDeProgreso("f$it", hoy.minusDays(it), Instant.EPOCH, null, if (it == 1L) EstadoDeFoto.PENDIENTE_DE_SUBIDA else EstadoDeFoto.SUBIDA)
            },
            onAtras = {},
            onAbrirFoto = {},
        )
    }
}
