package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import android.view.accessibility.AccessibilityManager
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo que el aviso "quitado" o "copiado" ofrece "Deshacer" (spec 4.6). */
private const val MILISEGUNDOS_PARA_DESHACER = 5_000L

/** Con TalkBack activo, 5 segundos no alcanzan para encontrar el botón (spec 4.9). */
private const val MILISEGUNDOS_PARA_DESHACER_CON_TALKBACK = 10_000L

/** Cantidad de problemas del servidor que se enumeran en el aviso antes de resumir con "y n más" (spec 10). */
internal const val PROBLEMAS_VISIBLES_DEL_PLAN = 3

/**
 * Muestra los avisos del constructor: lo que se quitó o se copió con "Deshacer" durante 5 segundos (si el coach lo toca,
 * llama a [onDeshacer]) y el aviso de un alimento que ya estaba en la comida, sin acción.
 */
@Composable
internal fun AvisosDelPlan(
    eventos: Flow<PlanEvento>,
    snackbarHostState: SnackbarHostState,
    onDeshacer: () -> Unit,
) {
    val resources = rememberResources()
    val accesibilidad = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    val accion = stringResource(R.string.plan_deshacer)
    val deshacer by rememberUpdatedState(onDeshacer)
    LaunchedEffect(eventos) {
        eventos.collect { evento ->
            val mensaje = when (evento) {
                is PlanEvento.DiaQuitado -> resources.getString(R.string.plan_dia_quitado, resources.nombreDelDiaConArticulo(evento.dia))
                is PlanEvento.DiaCopiado -> resources.getQuantityString(
                    R.plurals.plan_dia_copiado,
                    evento.destinos,
                    resources.nombreDelDiaConArticulo(evento.origen),
                    evento.destinos,
                )
                is PlanEvento.ComidaQuitada -> if (evento.nombre.isBlank()) {
                    resources.getString(R.string.plan_comida_quitada_sin_nombre)
                } else {
                    resources.getString(R.string.plan_comida_quitada, evento.nombre)
                }
                PlanEvento.AlimentoQuitado -> resources.getString(R.string.plan_alimento_quitado)
                is PlanEvento.AlimentoRepetido -> resources.getString(R.string.plan_alimento_repetido_aviso, evento.nombre)
            }
            if (evento is PlanEvento.AlimentoRepetido) {
                snackbarHostState.showSnackbar(mensaje, duration = SnackbarDuration.Short)
            } else {
                val tiempo = if (accesibilidad?.isTouchExplorationEnabled == true) {
                    MILISEGUNDOS_PARA_DESHACER_CON_TALKBACK
                } else {
                    MILISEGUNDOS_PARA_DESHACER
                }
                val resultado = withTimeoutOrNull(tiempo) {
                    snackbarHostState.showSnackbar(message = mensaje, actionLabel = accion, duration = SnackbarDuration.Indefinite)
                }
                if (resultado == SnackbarResult.ActionPerformed) deshacer()
            }
        }
    }
}

/**
 * Una fila seleccionable de 56 dp como mínimo, con tilde visible cuando está elegida (spec 1, punto 2): el estado lo
 * dicen el ícono y TalkBack, no el color. [detalle] es el texto de apoyo ("Tiene 2 comidas: se reemplazan").
 */
@Composable
internal fun FilaSeleccionable(
    titulo: String,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detalle: String? = null,
) {
    val colors = GlasserTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { selected = seleccionada },
        variant = GlassCardVariant.Small,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                if (detalle != null) {
                    Text(text = detalle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
            if (seleccionada) {
                GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 24.dp)
            } else {
                Spacer(Modifier.size(24.dp))
            }
        }
    }
}

/** "2 días · 4 comidas" del borrador, o "Sin días todavía". */
@Composable
internal fun resumenDelBorrador(state: ConstructorPlanUiState): String {
    val dias = state.borrador.dias.size
    val resources = rememberResources()
    return if (dias == 0) resources.getString(R.string.plan_resumen_sin_dias) else resources.resumenDelPlan(dias, state.cantidadDeComidas)
}
