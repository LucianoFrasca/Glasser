package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Línea simple de una serie de valores, del más viejo al más nuevo: sin ejes ni grilla, con un punto por valor y la
 * fecha del primero y del último debajo. Se dibuja con `Canvas`, sin librería. Resume la tendencia de un vistazo; el
 * dato exacto está en la lista de al lado, así que los puntos no se enfocan y TalkBack lee solo [descripcion].
 * Con menos de dos [valores] no dibuja nada.
 */
@Composable
fun WeightLineChart(
    valores: List<Float>,
    etiquetaInicial: String,
    etiquetaFinal: String,
    descripcion: String,
    modifier: Modifier = Modifier,
) {
    if (valores.size < 2) return
    val colors = GlasserTheme.colors
    val linea = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion }) {
        Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val radio = PuntoDp.dp.toPx() / 2
            val margen = radio + 2.dp.toPx()
            val minimo = valores.min()
            val rango = (valores.max() - minimo).takeIf { it > 0f } ?: 1f
            val ancho = size.width - 2 * margen
            val alto = size.height - 2 * margen
            val puntos = valores.mapIndexed { indice, valor ->
                Offset(
                    x = margen + ancho * indice / (valores.size - 1),
                    // Un peso más alto se dibuja más arriba. Con todos los valores iguales, a media altura.
                    y = if (valores.max() == minimo) size.height / 2 else margen + alto * (1f - (valor - minimo) / rango),
                )
            }
            val trazo = Path().apply {
                moveTo(puntos.first().x, puntos.first().y)
                puntos.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path = trazo,
                color = linea,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            puntos.forEach { drawCircle(color = linea, radius = radio, center = it) }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                text = etiquetaInicial,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = etiquetaFinal,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** Diámetro de cada punto. */
private const val PuntoDp = 8

@Preview(name = "Gráfico de peso", widthDp = 320)
@Composable
private fun WeightLineChartPreview() {
    GlassPreviewSurface {
        GlassCard {
            WeightLineChart(
                valores = listOf(74f, 73.5f, 73.2f, 73f, 72.5f),
                etiquetaInicial = "1 oct",
                etiquetaFinal = "30 oct",
                descripcion = "Gráfico de tu peso, de 74 a 72,5 kilos entre el 1 y el 30 de octubre",
            )
        }
    }
}
