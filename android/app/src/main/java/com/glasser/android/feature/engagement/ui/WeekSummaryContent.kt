package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassProgressBar
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import java.time.ZoneId

/**
 * Cuerpo de "Tu semana" (engagement.md 4.2): las tarjetas del resumen de una semana cerrada. Es la foto de la primera
 * lectura, así que siempre dice cuándo se calculó. Lo comparten el alumno y el coach: [vista] cambia la persona de los textos.
 */
@Composable
internal fun WeekSummaryContent(
    resumen: ResumenSemanal,
    hayRegistrosSinEnviar: Boolean,
    vista: VistaDeResumen = VistaDeResumen.Alumno,
) {
    val colors = GlasserTheme.colors
    val sinActividad = resumen.entrenamientos == 0 && resumen.comidasRegistradas == 0

    TarjetaDeEntrenamientos(resumen, vista)
    if (sinActividad) {
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(R.string.engagement_semana_sin_registros),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
    Spacer(Modifier.height(GlassSpacing.m))
    TarjetaDeComidas(resumen, vista)
    Spacer(Modifier.height(GlassSpacing.m))
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        FilaDeMetrica(
            etiqueta = stringResource(R.string.engagement_semana_racha_al_cierre),
            valor = pluralStringResource(R.plurals.engagement_racha_dias, resumen.rachaAlCierre, resumen.rachaAlCierre),
        )
        Spacer(Modifier.height(GlassSpacing.s))
        FilaDePeso(resumen.variacionPesoCentesimasKg, vista)
    }
    Spacer(Modifier.height(GlassSpacing.m))
    val calculado = resumen.calculadoEn.atZone(ZoneId.systemDefault())
    Text(
        text = stringResource(
            R.string.engagement_semana_calculado,
            diaDeLaSemanaYMes(calculado.toLocalDate()),
            horaDelDia(calculado.toLocalTime()),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
    Text(
        text = stringResource(R.string.engagement_semana_foto),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
    if (hayRegistrosSinEnviar) {
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.engagement_semana_pendientes),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun TarjetaDeEntrenamientos(resumen: ResumenSemanal, vista: VistaDeResumen) {
    val colors = GlasserTheme.colors
    val veces = pluralStringResource(R.plurals.engagement_semana_veces, resumen.entrenamientos, resumen.entrenamientos)
    val series = pluralStringResource(R.plurals.engagement_semana_series, resumen.series, resumen.series)
    val volumen = formatearVolumen(resumen.volumenCentesimasKg)
    val descripcion = stringResource(
        if (vista is VistaDeResumen.Coach) R.string.engagement_coach_entrenaste_cd else R.string.engagement_semana_entrenaste_cd,
        veces,
        series,
        volumen,
    )
    GlassCard(modifier = Modifier.fillMaxWidth().semantics { contentDescription = descripcion }) {
        Text(
            text = stringResource(
                if (vista is VistaDeResumen.Coach) R.string.engagement_coach_entrenaste else R.string.engagement_semana_entrenaste,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = veces, style = GlasserTheme.typography.numeralLarge, color = colors.textPrimary)
        Text(
            text = stringResource(R.string.engagement_semana_series_volumen, series, volumen),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun TarjetaDeComidas(resumen: ResumenSemanal, vista: VistaDeResumen) {
    val colors = GlasserTheme.colors
    val porcentaje = resumen.adherenciaCentesimas?.toInt()?.coerceIn(0, 100)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.engagement_semana_comidas),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        if (resumen.comidasAsignadas == 0) {
            Text(
                text = stringResource(
                    if (vista is VistaDeResumen.Coach) R.string.engagement_coach_sin_comidas else R.string.engagement_semana_sin_comidas,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
        } else {
            Text(
                text = pluralStringResource(
                    if (vista is VistaDeResumen.Coach) {
                        R.plurals.engagement_coach_comidas_registradas
                    } else {
                        R.plurals.engagement_semana_comidas_registradas
                    },
                    resumen.comidasAsignadas,
                    resumen.comidasRegistradas,
                    resumen.comidasAsignadas,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            // Sin adherencia (null) no hay barra ni porcentaje: nunca se muestra un 0 % que no es.
            if (porcentaje != null) {
                Spacer(Modifier.height(GlassSpacing.s))
                GlassProgressBar(
                    progress = porcentaje / 100f,
                    stateDescription = stringResource(R.string.engagement_semana_adherencia_cd, porcentaje),
                    height = 7.dp,
                )
                Spacer(Modifier.height(GlassSpacing.xs))
                // La barra ya lo dice para TalkBack: el texto visible no se lee dos veces.
                Text(
                    text = stringResource(R.string.engagement_semana_adherencia, porcentaje),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun FilaDePeso(variacionCentesimas: Long?, vista: VistaDeResumen) {
    val texto = when {
        variacionCentesimas == null -> stringResource(R.string.engagement_semana_peso_sin_datos)
        variacionCentesimas < 0 -> stringResource(
            if (vista is VistaDeResumen.Coach) R.string.engagement_coach_peso_bajo else R.string.engagement_semana_peso_bajo,
            formatearCentesimas(variacionCentesimas),
        )
        variacionCentesimas > 0 -> stringResource(
            if (vista is VistaDeResumen.Coach) R.string.engagement_coach_peso_subio else R.string.engagement_semana_peso_subio,
            formatearCentesimas(variacionCentesimas),
        )
        else -> stringResource(R.string.engagement_semana_peso_igual)
    }
    val flecha = when {
        variacionCentesimas == null || variacionCentesimas == 0L -> null
        variacionCentesimas < 0 -> R.drawable.ic_arrow_down
        else -> R.drawable.ic_arrow_up
    }
    FilaDeMetrica(etiqueta = stringResource(R.string.engagement_semana_peso), valor = texto, iconoDelValor = flecha)
}

/** Etiqueta y valor en una fila; con fuente grande pasan a dos líneas (etiqueta arriba, valor abajo). */
@Composable
private fun FilaDeMetrica(etiqueta: String, valor: String, iconoDelValor: Int? = null) {
    val colors = GlasserTheme.colors
    val apilada = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val etiquetaTexto: @Composable () -> Unit = {
        Text(text = etiqueta, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
    val valorTexto: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iconoDelValor != null) {
                // Decorativa: el texto ya dice si subió o bajó.
                GlassIcon(icon = iconoDelValor, tint = colors.textPrimary, size = 16.dp)
                Spacer(Modifier.width(GlassSpacing.xs))
            }
            Text(text = valor, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        }
    }
    if (apilada) {
        Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            etiquetaTexto()
            valorTexto()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            etiquetaTexto()
            Spacer(Modifier.width(GlassSpacing.s))
            valorTexto()
        }
    }
}
