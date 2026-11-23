package com.glasser.android.feature.perfil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE

/**
 * Confirmación de cierre de sesión (entrenamiento.md 0.7). Siempre se pregunta, porque volver a entrar necesita red. El cuerpo
 * se arma con los párrafos que apliquen, en el orden de la spec: siempre, sin conexión, entrenamiento en
 * curso y lo pendiente (con la cantidad de registros, o solo operaciones de la sesión). No hay opción de
 * descartar: los registros sin enviar quedan en el celular. "Cancelar" es la salida segura y recibe el foco
 * inicial.
 */
@Composable
internal fun DialogoCerrarSesion(
    envio: EstadoDeEnvio,
    hayEntrenamientoEnCurso: Boolean,
    sinConexion: Boolean,
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.entrenamiento_logout_titulo),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                Parrafo(stringResource(R.string.entrenamiento_logout_siempre), colors.textSecondary)
                if (sinConexion) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_sin_conexion), colors.textSecondary)
                }
                if (hayEntrenamientoEnCurso) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_en_curso), colors.textSecondary)
                }
                if (envio.registrosSinEnviar > 0) {
                    Parrafo(
                        pluralStringResource(
                            R.plurals.entrenamiento_logout_series_pendientes,
                            envio.registrosSinEnviar,
                            envio.registrosSinEnviar,
                        ),
                        colors.textSecondary,
                    )
                } else if (envio.hayOtrasOperacionesSinEnviar) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_otras_pendientes), colors.textSecondary)
                }
            }
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_cancelar),
                onClick = onCancelar,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_confirmar),
                onClick = onConfirmar,
            )
        },
    )
}

/**
 * Confirmación de eliminar la cuenta (perfil.md 6.3): lista lo que se borra, avisa cuántos registros sin enviar se
 * pierden y, si no hay conexión, lo dice. Mientras se elimina el diálogo no se puede cerrar y "Cancelar" queda
 * deshabilitado; si falla, sigue abierto con el motivo y los botones vuelven a estar disponibles. "Cancelar" es la
 * salida segura y recibe el foco inicial. Con fuente grande los botones se apilan.
 */
@Composable
internal fun DialogoEliminarCuenta(
    estado: EstadoDeEliminacion.Abierta,
    envio: EstadoDeEnvio,
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val foco = remember { FocusRequester() }
    val botonesApilados = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val categorias = listOf(
        R.string.perfil_eliminar_item_entrenamientos,
        R.string.perfil_eliminar_item_comidas,
        R.string.perfil_eliminar_item_peso_fotos,
        R.string.perfil_eliminar_item_plan,
        R.string.perfil_eliminar_item_salud,
    )
    GlassDialog(
        // Mientras se elimina no se cierra con atrás ni tocando afuera.
        onDismiss = { if (!estado.eliminando) onCancelar() },
        titulo = stringResource(R.string.perfil_eliminar_dialogo_titulo),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                Parrafo(stringResource(R.string.perfil_eliminar_dialogo_intro), colors.textSecondary)
                Column(
                    modifier = Modifier.semantics { collectionInfo = CollectionInfo(rowCount = categorias.size, columnCount = 1) },
                    verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                ) {
                    categorias.forEachIndexed { indice, categoria ->
                        Row(
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                collectionItemInfo = CollectionItemInfo(
                                    rowIndex = indice,
                                    rowSpan = 1,
                                    columnIndex = 0,
                                    columnSpan = 1,
                                )
                            },
                        ) {
                            // La viñeta es decorativa: TalkBack lee solo el texto, con su posición en la lista.
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                            Spacer(Modifier.width(GlassSpacing.s))
                            Text(
                                text = stringResource(categoria),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
                if (envio.registrosSinEnviar > 0) {
                    Parrafo(
                        pluralStringResource(
                            R.plurals.perfil_eliminar_pendientes,
                            envio.registrosSinEnviar,
                            envio.registrosSinEnviar,
                        ),
                        colors.textSecondary,
                    )
                } else if (envio.hayOtrasOperacionesSinEnviar) {
                    Parrafo(stringResource(R.string.perfil_eliminar_pendientes_otras), colors.textSecondary)
                }
                Parrafo(stringResource(R.string.perfil_eliminar_dialogo_cierre), colors.textSecondary)
                if (estado.sinConexion) {
                    Parrafo(stringResource(R.string.perfil_eliminar_sin_conexion_aviso), colors.textSecondary)
                }
            }
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            val cancelar: @Composable () -> Unit = {
                GlassTextButton(
                    text = stringResource(R.string.perfil_eliminar_cancelar),
                    onClick = onCancelar,
                    enabled = !estado.eliminando,
                    tone = GlassTextButtonTone.Accent,
                    modifier = Modifier.focusRequester(foco),
                )
            }
            val confirmar: @Composable () -> Unit = {
                val descripcion = stringResource(R.string.perfil_eliminar_confirmar_descripcion)
                GlassDestructiveButton(
                    text = stringResource(R.string.perfil_eliminar_confirmar),
                    onClick = onConfirmar,
                    enabled = !estado.eliminando,
                    modifier = Modifier.semantics { contentDescription = descripcion },
                )
            }
            // El estado va acá y no en el contenido: el contenido scrollea y con fuente grande el aviso quedaba
            // fuera de pantalla, así que el alumno tocaba "Eliminar" y no veía que pasaba algo.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
            ) {
                if (estado.eliminando) {
                    EliminandoLaCuenta()
                } else if (estado.error != null) {
                    GlassErrorBanner(
                        message = stringResource(
                            when (estado.error) {
                                ErrorAlEliminar.SinConexion -> R.string.perfil_eliminar_sin_conexion
                                ErrorAlEliminar.Otro -> R.string.perfil_eliminar_error
                            },
                        ),
                        assertive = true,
                        icon = if (estado.error == ErrorAlEliminar.SinConexion) R.drawable.ic_cloud_off else R.drawable.ic_alert,
                    )
                }
                if (botonesApilados) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                    ) {
                        confirmar()
                        cancelar()
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s, Alignment.End),
                    ) {
                        cancelar()
                        confirmar()
                    }
                }
            }
        },
    )
}

/** "Eliminando tu cuenta…": TalkBack lo anuncia sin interrumpir. */
@Composable
private fun EliminandoLaCuenta() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(GlassSpacing.s))
        Text(
            text = stringResource(R.string.perfil_eliminar_cargando),
            style = MaterialTheme.typography.bodyMedium,
            color = GlasserTheme.colors.textPrimary,
        )
    }
}

@Composable
private fun Parrafo(texto: String, color: Color) {
    Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = color)
}
