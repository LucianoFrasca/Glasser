package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Contenedor de diálogo del sistema de diseño. Usa `extraLarge` (28 dp) como indica la sección 4
 * del sistema para diálogos. El foco de TalkBack entra al título al abrirse
 * ([DialogProperties] por defecto + `heading()` en el título).
 *
 * @param onDismiss se llama cuando el usuario toca fuera del diálogo o presiona atrás.
 * @param titulo encabezado del diálogo; se anuncia como `heading` en TalkBack.
 * @param contenido área de cuerpo, con scroll si no entra.
 * @param acciones fila de botones al pie (1 o 2 botones).
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    titulo: String,
    contenido: @Composable () -> Unit,
    acciones: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = GlassSpacing.MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = GlassSpacing.l)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.extraLarge,
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = MaterialTheme.shapes.extraLarge,
                )
                .padding(GlassSpacing.xxl),
        ) {
            Column {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleMedium,
                    color = GlasserTheme.colors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(GlassSpacing.l))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    contenido()
                }
                Spacer(Modifier.height(GlassSpacing.xxl))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s, androidx.compose.ui.Alignment.End),
                ) {
                    acciones()
                }
            }
        }
    }
}

@Preview(name = "Diálogo", widthDp = 360)
@Composable
private fun GlassDialogPreview() {
    GlasserTheme {
        GlassDialog(
            onDismiss = {},
            titulo = "¿Dar de baja a Tomás?",
            contenido = {
                Text(
                    text = "Va a dejar de ver su rutina y su plan. Esta acción no se puede deshacer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlasserTheme.colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = "cancelar", onClick = {})
                GlassDestructiveButton(
                    text = "dar de baja",
                    onClick = {},
                    modifier = Modifier,
                    enabled = false,
                )
            },
        )
    }
}
