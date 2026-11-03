package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.feature.alumnos.ui.AvatarIniciales
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Una fila del tablero (engagement.md 4.3): una sola tarjeta clickeable que abre el detalle del alumno y que TalkBack lee
 * de corrido ("Julia Pérez, sin actividad, 2 alertas abiertas, entrenó 0 veces…"). Sin botones adentro. Es un componente
 * propio porque tiene su orden de lectura. [hoy] es el día en la zona del celular, para decir "hace 5 días".
 */
@Composable
internal fun StudentOverviewCard(alumno: AlumnoEnTablero, hoy: LocalDate, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val sinActividad = stringResource(R.string.engagement_tablero_chip_sin_actividad)
    val cantidadDeAlertas = alumno.alertasAbiertas.size
    val chipDeAlertas = pluralStringResource(R.plurals.engagement_tablero_chip_alertas, cantidadDeAlertas, cantidadDeAlertas)
    val alertasCd = pluralStringResource(R.plurals.engagement_tablero_alertas_abiertas_cd, cantidadDeAlertas, cantidadDeAlertas)

    val entreno = if (alumno.entrenamientosSemana == 0) {
        stringResource(R.string.engagement_tablero_no_entreno)
    } else {
        pluralStringResource(
            R.plurals.engagement_tablero_entreno,
            alumno.entrenamientosSemana,
            alumno.entrenamientosSemana,
        )
    }
    val porcentaje = alumno.adherenciaCentesimas?.toInt()?.coerceIn(0, 100)
    val adherencia = if (porcentaje == null) {
        stringResource(R.string.engagement_tablero_sin_plan)
    } else {
        stringResource(R.string.engagement_tablero_adherencia, porcentaje)
    }
    val adherenciaCd = if (porcentaje == null) adherencia else stringResource(R.string.engagement_tablero_adherencia_cd, porcentaje)
    val racha = if (alumno.rachaActual <= 0) {
        stringResource(R.string.engagement_tablero_sin_racha)
    } else {
        pluralStringResource(R.plurals.engagement_tablero_racha, alumno.rachaActual, alumno.rachaActual)
    }
    val ultima = textoDeUltimaActividad(alumno.ultimaActividad, hoy)

    val descripcion = buildList {
        add(alumno.nombre)
        if (alumno.inactivo) add(sinActividad)
        if (cantidadDeAlertas > 0) add(alertasCd)
        add(entreno)
        add(adherenciaCd)
        add(racha)
        add(ultima)
    }.joinToString(", ")
    val verDetalle = stringResource(R.string.engagement_tablero_ver_detalle_cd, alumno.nombre)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = descripcion
                // Solo pone la etiqueta del toque (TalkBack: "toque dos veces para ver el detalle de Julia"); la acción es la de la tarjeta.
                onClick(label = verDetalle, action = null)
            },
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            AvatarIniciales(nombre = alumno.nombre)
            Column(modifier = Modifier.weight(1f)) {
                // El nombre nunca se trunca: crece en líneas con la fuente grande.
                Text(text = alumno.nombre, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                if (alumno.inactivo || cantidadDeAlertas > 0) {
                    Spacer(Modifier.height(GlassSpacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                        verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                    ) {
                        if (alumno.inactivo) {
                            // Violeta Info con ícono y texto: nada depende solo del color y no hay un tono de advertencia (D-176).
                            GlassStatusChip(text = sinActividad, tone = GlassStatusTone.Info, icon = R.drawable.ic_alert)
                        }
                        if (cantidadDeAlertas > 0) {
                            GlassStatusChip(text = chipDeAlertas, tone = GlassStatusTone.Neutral)
                        }
                    }
                }
                Spacer(Modifier.height(GlassSpacing.s))
                // Dos líneas de datos; con fuente grande, una por dato.
                val lineas = if (fuenteGrande) {
                    listOf(entreno, adherencia, racha, ultima)
                } else {
                    listOf("$entreno · $adherencia", "$racha · $ultima")
                }
                lineas.forEach { linea ->
                    Text(text = linea, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
            // Decorativo: la tarjeta entera ya es un botón.
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
    }
}

/** "Última actividad: hoy / ayer / hace N días", o "Todavía no entrenó" si nunca hubo (engagement.md 6.3). */
@Composable
private fun textoDeUltimaActividad(ultima: LocalDate?, hoy: LocalDate): String {
    if (ultima == null) return stringResource(R.string.engagement_tablero_ultima_nunca)
    val dias = ChronoUnit.DAYS.between(ultima, hoy).coerceAtLeast(0).toInt()
    return when (dias) {
        0 -> stringResource(R.string.engagement_tablero_ultima_hoy)
        1 -> stringResource(R.string.engagement_tablero_ultima_ayer)
        else -> pluralStringResource(R.plurals.engagement_tablero_ultima_dias, dias, dias)
    }
}
