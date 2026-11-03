package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone

/**
 * Las dos tarjetas de engagement del detalle del alumno (engagement.md 4.5): "Alertas", con el contador de abiertas si se
 * conoce, y "Resumen semanal". Con alumnos activos (el detalle solo las muestra para ellos) se pueden abrir siempre: sin conexión muestran su propio estado.
 */
@Composable
fun EntradasDeEngagement(
    alertasAbiertas: Int?,
    onAbrirAlertas: () -> Unit,
    onAbrirResumen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
        val alertas = stringResource(R.string.engagement_entrada_alertas)
        val abiertas = alertasAbiertas?.let { pluralStringResource(R.plurals.engagement_entrada_alertas_abiertas, it, it) }
        TarjetaDeEntrada(
            titulo = alertas,
            chip = abiertas,
            descripcion = listOfNotNull(alertas, abiertas).joinToString(", "),
            onClick = onAbrirAlertas,
        )
        val resumen = stringResource(R.string.engagement_entrada_resumen)
        TarjetaDeEntrada(titulo = resumen, chip = null, descripcion = resumen, onClick = onAbrirResumen)
    }
}

@Composable
private fun TarjetaDeEntrada(titulo: String, chip: String?, descripcion: String, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (chip != null) GlassStatusChip(text = chip, tone = GlassStatusTone.Info)
            // Decorativo: la tarjeta entera ya es un botón.
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
    }
}

@Preview(name = "Entradas de engagement", widthDp = 360, heightDp = 240)
@Composable
private fun EntradasDeEngagementPreview() {
    GlasserTheme {
        EntradasDeEngagement(alertasAbiertas = 2, onAbrirAlertas = {}, onAbrirResumen = {})
    }
}
