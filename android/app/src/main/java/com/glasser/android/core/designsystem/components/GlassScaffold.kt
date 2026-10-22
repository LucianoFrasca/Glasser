package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Barra superior simple y transparente (se ve el degradé). El título es un encabezado para
 * TalkBack y admite dos renglones con fuente grande. Los insets de la barra de estado los maneja
 * [GlassScreen].
 */
@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = GlasserTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        action?.invoke()
    }
}

/**
 * Contenedor de pantalla: pinta el [GlassGradient] a ventana completa, detrás de las barras del
 * sistema (edge-to-edge), y centra el contenido con ancho máximo de 560 dp. El degradé queda
 * fijo; solo scrollea el contenido, salvo con [scrollable] en false: entonces el contenido no
 * scrollea y la pantalla puede alojar una lista perezosa (`LazyColumn`) que ocupe el resto con
 * `weight(1f)`. No tiene estado propio: cada pantalla aporta cargando,
 * vacío, error y sin conexión.
 */
@Composable
fun GlassScreen(
    modifier: Modifier = Modifier,
    gradient: GlassGradient = GlassGradient.Default,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(gradient.brush()),
    ) {
        val margin = if (maxWidth >= GlassSpacing.WideBreakpoint) {
            GlassSpacing.ScreenMarginWide
        } else {
            GlassSpacing.ScreenMargin
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = GlassSpacing.MaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = margin),
            ) { topBar() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = GlassSpacing.MaxContentWidth)
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = margin),
                content = content,
            )
            bottomBar()
        }
    }
}

@Preview(name = "Pantalla", widthDp = 360, heightDp = 480)
@Composable
private fun GlassScreenPreview() {
    GlasserTheme {
        GlassScreen(
            topBar = {
                GlassTopBar(
                    title = "Título de la pantalla",
                    navigation = {
                        GlassIconButton(
                            icon = R.drawable.ic_arrow_left,
                            contentDescription = "Volver",
                            onClick = {},
                        )
                    },
                )
            },
        ) {
            Text(
                text = "Contenido",
                style = MaterialTheme.typography.bodyLarge,
                color = GlasserTheme.colors.textPrimary,
            )
        }
    }
}
