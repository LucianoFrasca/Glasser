package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.components.GlassPhotoThumb
import com.glasser.android.core.designsystem.components.LadoMinimoDeMiniatura
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.rutinas.ui.rememberResources
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.res.stringResource
import com.glasser.android.R
import java.io.File

/**
 * Cuántas columnas entran con [anchoDisponible] sin que una celda baje de [LadoMinimoDeMiniatura], y con 2 como piso:
 * a 320 dp, o con la fuente grande, la grilla pasa de 3 a 2 columnas (progreso.md 9).
 */
internal fun columnasDeLaGrilla(anchoDisponible: Dp, escalaDeFuente: Float, separacion: Dp = GlassSpacing.s): Int {
    if (escalaDeFuente >= ESCALA_DE_FUENTE_GRANDE) return 2
    val celda = (anchoDisponible - separacion * 2) / 3
    return if (celda >= LadoMinimoDeMiniatura) 3 else 2
}

/** La miniatura de [foto], con su fecha, su marca de envío y su descripción para TalkBack. */
@Composable
internal fun MiniaturaDeFoto(foto: FotoDeProgreso, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val resources = rememberResources()
    GlassPhotoThumb(
        imagen = foto.rutaLocal?.let(::File),
        fecha = fechaCorta(foto.fecha),
        descripcion = resources.descripcionDeMiniatura(foto),
        etiquetaDeAccion = stringResource(R.string.progreso_miniatura_abrir),
        onClick = onClick,
        modifier = modifier,
        marca = resources.marcaDeLaFoto(foto),
        iconoDeMarca = iconoDeLaMarca(foto.estado),
    )
}

/** Las [fotos] en filas de 3 o de 2 columnas según el ancho y la fuente. No scrollea: va dentro de la pantalla que scrollea. */
@Composable
internal fun GrillaDeFotos(fotos: List<FotoDeProgreso>, onAbrirFoto: (String) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columnas = columnasDeLaGrilla(maxWidth, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            fotos.chunked(columnas).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                    fila.forEach { foto -> MiniaturaDeFoto(foto, onClick = { onAbrirFoto(foto.id) }, modifier = Modifier.weight(1f)) }
                    // La última fila incompleta deja las celdas del mismo tamaño que las de arriba.
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Cuántas miniaturas muestra Progreso antes de "Ver todas": dos filas de tres. */
internal const val FOTOS_EN_PROGRESO = 6

