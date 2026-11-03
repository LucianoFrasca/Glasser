package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassProgressBar
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.feature.engagement.domain.Racha
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Tarjeta de racha de Hoy (engagement.md 4.1 y 6.1): composición de [GlassCard] `Small`, sin estilo propio. Se lee
 * como una sola unidad (la barra de días activos lleva el texto de estado y su versión visible no se repite para
 * TalkBack); "Ver tu semana" queda como foco aparte. [ahora] sirve para "Actualizado hace…".
 */
@Composable
fun StreakCard(
    estado: RachaUiState,
    ahora: Instant,
    onVerSemana: () -> Unit,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (estado) {
        RachaUiState.Cargando -> EsqueletoDeRacha(modifier)
        is RachaUiState.SinDatos -> SinDatosDeRacha(estado, onReintentar, modifier)
        is RachaUiState.Contenido -> ContenidoDeRacha(estado, ahora, onVerSemana, modifier)
    }
}

@Composable
private fun EsqueletoDeRacha(modifier: Modifier) {
    val descripcion = stringResource(R.string.engagement_racha_cargando)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { stateDescription = descripcion },
        variant = GlassCardVariant.Small,
    ) {
        repeat(3) { indice ->
            if (indice > 0) Spacer(Modifier.height(GlassSpacing.s))
            Box(
                Modifier
                    .fillMaxWidth(if (indice == 0) 0.4f else 0.8f)
                    .height(20.dp)
                    .background(GlasserTheme.colors.progressTrack, MaterialTheme.shapes.small),
            )
        }
    }
}

@Composable
private fun SinDatosDeRacha(estado: RachaUiState.SinDatos, onReintentar: () -> Unit, modifier: Modifier) {
    val colors = GlasserTheme.colors
    GlassCard(modifier = modifier.fillMaxWidth(), variant = GlassCardVariant.Small) {
        Text(
            text = stringResource(
                if (estado.sinConexion) {
                    R.string.engagement_racha_sin_conexion_sin_cache
                } else {
                    R.string.engagement_racha_error_sin_cache
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(GlassSpacing.s))
        GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
    }
}

@Composable
private fun ContenidoDeRacha(
    estado: RachaUiState.Contenido,
    ahora: Instant,
    onVerSemana: () -> Unit,
    modifier: Modifier,
) {
    val colors = GlasserTheme.colors
    val racha = estado.racha
    val primeraVez = racha.maxima == 0 && racha.ultimaActividad == null
    val dias = racha.diasActivosEstaSemana.coerceIn(0, DIAS_DE_LA_SEMANA)
    val textoActivos = stringResource(R.string.engagement_racha_activos, dias)

    GlassCard(modifier = modifier.fillMaxWidth(), variant = GlassCardVariant.Small) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIcon(icon = R.drawable.ic_flame, tint = MaterialTheme.colorScheme.primary, size = 16.dp)
            Spacer(Modifier.width(GlassSpacing.xs))
            Text(
                text = stringResource(R.string.engagement_racha_etiqueta),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xs))
        when {
            primeraVez -> {
                Titulo(stringResource(R.string.engagement_racha_primera_titulo))
                Linea(stringResource(R.string.engagement_racha_primera_cuerpo), secundaria = true)
            }
            racha.actual == 0 -> {
                Titulo(stringResource(R.string.engagement_racha_en_cero_titulo))
                Linea(stringResource(R.string.engagement_racha_en_cero_cuerpo), secundaria = true)
            }
            else -> Text(
                text = pluralStringResource(R.plurals.engagement_racha_dias, racha.actual, racha.actual),
                style = GlasserTheme.typography.numeralMedium,
                color = colors.textPrimary,
            )
        }
        if (racha.maxima > 0) {
            Linea(pluralStringResource(R.plurals.engagement_racha_maxima, racha.maxima, racha.maxima), secundaria = true)
        }
        if (!primeraVez) {
            Spacer(Modifier.height(GlassSpacing.s))
            GlassProgressBar(progress = dias / DIAS_DE_LA_SEMANA.toFloat(), stateDescription = textoActivos, height = 7.dp)
            Spacer(Modifier.height(GlassSpacing.xs))
            // La barra ya dice esto para TalkBack: el texto visible no se lee dos veces.
            Text(
                text = textoActivos,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        // Con registros sin enviar se reemplaza la línea de riesgo: no se le dice "hoy sumás" a quien ya registró (0.3).
        when {
            estado.hayPendientes -> Linea(stringResource(R.string.engagement_racha_pendiente), secundaria = false)
            racha.enRiesgoHoy && !primeraVez -> Linea(stringResource(R.string.engagement_racha_en_riesgo), secundaria = false)
        }
        if (estado.actualizacion == Actualizacion.ConError) {
            Linea(stringResource(R.string.engagement_racha_error_con_cache), secundaria = true)
        }
        if (estado.actualizacion != Actualizacion.AlDia) {
            Linea(textoDeAntiguedad(antiguedadDe(Duration.between(racha.actualizadaEn, ahora))), secundaria = true)
        }
        Spacer(Modifier.height(GlassSpacing.s))
        GlassTextButton(
            text = stringResource(R.string.engagement_ver_tu_semana),
            onClick = onVerSemana,
            showChevron = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Titulo(texto: String) {
    Text(text = texto, style = MaterialTheme.typography.titleMedium, color = GlasserTheme.colors.textPrimary)
}

@Composable
private fun Linea(texto: String, secundaria: Boolean) {
    val colors = GlasserTheme.colors
    Text(
        text = texto,
        style = MaterialTheme.typography.bodySmall,
        color = if (secundaria) colors.textSecondary else colors.textPrimary,
    )
}

/** "Actualizado hace 3 h" (0.4). */
@Composable
internal fun textoDeAntiguedad(antiguedad: Antiguedad): String = when (antiguedad) {
    Antiguedad.MenosDeUnMinuto -> stringResource(R.string.engagement_actualizado_menos_de_un_minuto)
    is Antiguedad.Minutos -> stringResource(R.string.engagement_actualizado_minutos, antiguedad.cantidad.toInt())
    is Antiguedad.Horas -> stringResource(R.string.engagement_actualizado_horas, antiguedad.cantidad.toInt())
    Antiguedad.Ayer -> stringResource(R.string.engagement_actualizado_ayer)
    is Antiguedad.Dias -> pluralStringResource(
        R.plurals.engagement_actualizado_dias,
        antiguedad.cantidad.toInt(),
        antiguedad.cantidad.toInt(),
    )
}

private val RACHA_DE_EJEMPLO = Racha(
    actual = 5,
    maxima = 12,
    ultimaActividad = LocalDate.of(2026, 11, 2),
    enRiesgoHoy = true,
    diasActivosEstaSemana = 4,
    actualizadaEn = Instant.parse("2026-11-03T09:00:00Z"),
)

@Preview(name = "Racha — en riesgo", widthDp = 360)
@Composable
private fun StreakCardPreview() {
    GlasserTheme {
        StreakCard(
            estado = RachaUiState.Contenido(RACHA_DE_EJEMPLO, Actualizacion.SinConexion),
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
            onVerSemana = {},
            onReintentar = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(name = "Racha — 200 % a 320 dp", widthDp = 320, fontScale = 2f)
@Composable
private fun StreakCardFuenteGrandePreview() {
    GlasserTheme {
        StreakCard(
            estado = RachaUiState.Contenido(RACHA_DE_EJEMPLO),
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
            onVerSemana = {},
            onReintentar = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(name = "Racha — sin datos", widthDp = 360)
@Composable
private fun StreakCardSinDatosPreview() {
    GlasserTheme {
        StreakCard(
            estado = RachaUiState.SinDatos(sinConexion = false),
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
            onVerSemana = {},
            onReintentar = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
