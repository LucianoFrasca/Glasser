package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlasserTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class GlassStepperStyle { Box, Pill }

private const val RepeatDelayMillis = 500L
private const val RepeatIntervalMillis = 125L

/**
 * Selector −/valor/+. Un toque suma o resta [step]; mantener presionado repite a los 500 ms y luego
 * unas 8 veces por segundo, con háptica en cada paso. El botón del extremo se deshabilita en
 * [min] y [max]. El llamador pasa los textos ya formateados y localizados: [valueText] es lo que se
 * ve, [valueDescription] lo que lee TalkBack ("8 repeticiones"), y las etiquetas de los botones
 * dicen qué suman o restan ("Sumar 2,5 kilos"). Si el valor necesita un formato propio (por ejemplo
 * segundos como "1 min 30 s"), se pasa [valueFormatter] y tiene prioridad sobre [valueText]; sin
 * ninguno de los dos se muestra el valor como entero. Con [maxFontScale] la cifra y su [unit] no crecen
 * más que esa escala de fuente: para valores largos con la fuente grande.
 */
@Composable
fun GlassStepper(
    value: Double,
    onValueChange: (Double) -> Unit,
    valueDescription: String,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
    valueText: String? = null,
    step: Double = 1.0,
    min: Double = 0.0,
    max: Double = Double.POSITIVE_INFINITY,
    unit: String? = null,
    style: GlassStepperStyle = GlassStepperStyle.Box,
    enabled: Boolean = true,
    valueFormatter: ((Double) -> String)? = null,
    maxFontScale: Float? = null,
) {
    val colors = GlasserTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    fun stepBy(direction: Int) {
        val next = (currentValue + direction * step).coerceIn(min, max)
        if (next != currentValue) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnValueChange(next)
        }
    }

    val isPill = style == GlassStepperStyle.Pill
    val buttonShape: Shape = if (isPill) CircleShape else MaterialTheme.shapes.small

    val densidadDelValor = densidadConTopeDeFuente(maxFontScale)
    val valueContent: @Composable () -> Unit = {
        CompositionLocalProvider(LocalDensity provides densidadDelValor) {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { stateDescription = valueDescription },
                verticalAlignment = Alignment.Bottom,
            ) {
                // Una cifra larga con fuente grande se achica hasta entrar, en vez de cortarse o apretar los botones.
                val estiloDelValor = GlasserTheme.typography.numeralMedium
                BasicText(
                    text = valueFormatter?.invoke(value) ?: valueText ?: value.toInt().toString(),
                    style = estiloDelValor.copy(
                        color = if (enabled) colors.textPrimary else colors.textDisabled,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = estiloDelValor.fontSize),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (unit != null) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) colors.textSecondary else colors.textDisabled,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }

    Row(
        modifier = if (isPill) {
            modifier
                .heightIn(min = 56.dp)
                .background(colors.controlFill, GlassPill)
                .border(1.dp, colors.controlBorder, GlassPill)
                .padding(horizontal = 4.dp)
        } else {
            modifier
        },
        horizontalArrangement = Arrangement.spacedBy(if (isPill) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperButton(
            icon = R.drawable.ic_minus,
            label = decreaseLabel,
            enabled = enabled && value > min,
            shape = buttonShape,
            isPill = isPill,
            onStep = { stepBy(-1) },
        )
        if (isPill) {
            Box(modifier = Modifier.weight(1f, fill = false).widthIn(min = 72.dp), contentAlignment = Alignment.Center) { valueContent() }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(min = 64.dp)
                    .heightIn(min = 48.dp)
                    .background(colors.stepperCenterFill, buttonShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { valueContent() }
        }
        StepperButton(
            icon = R.drawable.ic_plus,
            label = increaseLabel,
            enabled = enabled && value < max,
            shape = buttonShape,
            isPill = isPill,
            onStep = { stepBy(1) },
        )
    }
}

@Composable
private fun StepperButton(
    @DrawableRes icon: Int,
    label: String,
    enabled: Boolean,
    shape: Shape,
    isPill: Boolean,
    onStep: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val currentOnStep by rememberUpdatedState(onStep)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // Marca que el toque actual ya repitió: al soltar, el clic no debe sumar un paso más.
    val repeated = remember { BooleanArray(1) }

    Box(
        modifier = Modifier
            .size(width = if (isPill) 48.dp else 52.dp, height = 48.dp)
            .glassFocusRing(focused, shape, colors.focusRing)
            .clip(shape)
            .background(if (enabled) (if (isPill) colors.iconButtonFill else colors.controlFill) else colors.disabledFill)
            .then(if (enabled) Modifier.border(1.dp, colors.controlBorder, shape) else Modifier)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                coroutineScope {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        repeated[0] = false
                        val job = launch {
                            delay(RepeatDelayMillis)
                            repeated[0] = true
                            while (true) {
                                currentOnStep()
                                delay(RepeatIntervalMillis)
                            }
                        }
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        job.cancel()
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    if (repeated[0]) repeated[0] = false else currentOnStep()
                },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        GlassIcon(
            icon = icon,
            tint = if (enabled) colors.textPrimary else colors.textDisabled,
            size = 24.dp,
        )
    }
}

@Preview(name = "Stepper", widthDp = 360)
@Composable
private fun GlassStepperPreview() {
    GlassPreviewSurface {
        GlassStepper(
            value = 8.0,
            onValueChange = {},
            valueText = "8",
            valueDescription = "8 repeticiones",
            decreaseLabel = "Restar 1 repetición",
            increaseLabel = "Sumar 1 repetición",
        )
        GlassStepper(
            value = 0.0,
            onValueChange = {},
            valueText = "0",
            valueDescription = "0 kilos",
            decreaseLabel = "Restar 2,5 kilos",
            increaseLabel = "Sumar 2,5 kilos",
            step = 2.5,
            unit = "kg",
        )
        GlassStepper(
            value = 4.0,
            onValueChange = {},
            valueText = "4",
            valueDescription = "4 días",
            decreaseLabel = "Restar un día",
            increaseLabel = "Sumar un día",
            unit = "días",
            style = GlassStepperStyle.Pill,
        )
    }
}
