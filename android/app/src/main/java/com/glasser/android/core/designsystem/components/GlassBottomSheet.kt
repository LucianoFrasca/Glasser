package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme

/** Radio de las esquinas superiores de la hoja: el `extraLarge` del sistema (28 dp). */
private val RadioDeLaHoja = 28.dp

/**
 * Hoja inferior modal del sistema de diseño, sobre `ModalBottomSheet` de M3: fondo `surfaceVariant`, esquinas
 * superiores de 28 dp, asa visual y el scrim del tema. La lista de fondo conserva su estado mientras está abierta.
 *
 * Es modal para TalkBack: el contenido de atrás queda fuera del árbol de accesibilidad y la hoja se anuncia con
 * [titulo] (`paneTitle`). Al abrirse el foco entra al título, no al primer campo, para no abrir el teclado sin que
 * nadie lo pida. [titulo] admite varios renglones y con fuente al 200 % el cuerpo scrollea por dentro; [pie]
 * (la acción primaria) queda fijo debajo del cuerpo y sube con el teclado.
 *
 * @param onDismiss se llama con el botón de cerrar, el gesto hacia abajo, atrás o un toque en el scrim.
 * @param titulo encabezado de la hoja; es un `heading` para TalkBack.
 * @param cerrarDescripcion `contentDescription` del botón de cerrar (por ejemplo "Cerrar").
 * @param devolverFoco el elemento que abrió la hoja: al cerrarse recibe el foco (spec 7.7); si ya no está, no pasa nada.
 * @param pie acción primaria fija al pie, o `null` si no hay.
 * @param contenido cuerpo de la hoja, con scroll.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassBottomSheet(
    onDismiss: () -> Unit,
    titulo: String,
    cerrarDescripcion: String,
    modifier: Modifier = Modifier,
    devolverFoco: FocusRequester? = null,
    pie: (@Composable () -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    DisposableEffect(devolverFoco) {
        onDispose { devolverFoco?.let { runCatching { it.requestFocus() } } }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = RadioDeLaHoja, topEnd = RadioDeLaHoja),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = GlasserTheme.colors.textPrimary,
        dragHandle = { AsaDeLaHoja() },
    ) {
        CuerpoDeLaHoja(titulo, cerrarDescripcion, onDismiss, pie, contenido)
    }
}

/** El contenido de [GlassBottomSheet], aparte de la ventana para poder verse en una preview. */
@Composable
internal fun CuerpoDeLaHoja(
    titulo: String,
    cerrarDescripcion: String,
    onDismiss: () -> Unit,
    pie: (@Composable () -> Unit)?,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val focoDelTitulo = remember { FocusRequester() }
    // Después del primer cuadro: pedir el foco antes de que el título esté puesto en pantalla falla.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoDelTitulo.requestFocus() }
    }

    Column(
        modifier = Modifier
            .widthIn(max = GlassSpacing.MaxContentWidth)
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = GlassSpacing.ScreenMargin)
            .semantics { paneTitle = titulo },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleLarge,
                color = GlasserTheme.colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focoDelTitulo)
                    .focusable()
                    .semantics { heading() },
            )
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = cerrarDescripcion,
                onClick = onDismiss,
            )
        }
        Spacer(Modifier.height(GlassSpacing.s))
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            content = contenido,
        )
        if (pie != null) {
            Spacer(Modifier.height(GlassSpacing.l))
            pie()
        }
        Spacer(Modifier.height(GlassSpacing.l))
    }
}

/** El asa de arrastre: 32 x 4 dp, decorativa (la hoja se cierra también con el botón y con atrás). */
@Composable
private fun AsaDeLaHoja() {
    Box(
        modifier = Modifier
            .padding(vertical = GlassSpacing.m)
            .size(width = 32.dp, height = 4.dp)
            .background(GlasserTheme.colors.textSecondary, GlassPill),
    )
}

@Preview(name = "Hoja inferior", widthDp = 360, heightDp = 480)
@Composable
private fun GlassBottomSheetPreview() {
    GlasserTheme {
        Column(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsaDeLaHoja()
            CuerpoDeLaHoja(
                titulo = "Yogur natural",
                cerrarDescripcion = "Cerrar",
                onDismiss = {},
                pie = { GlassPrimaryButton(text = "Agregar alimento", onClick = {}) },
            ) {
                Text(
                    text = "Contenido de la hoja",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlasserTheme.colors.textSecondary,
                )
            }
        }
    }
}
