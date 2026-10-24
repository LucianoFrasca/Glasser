package com.glasser.android.core.designsystem.gallery

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassBottomNav
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNavDestination
import com.glasser.android.core.designsystem.components.GlassNumeralDisplay
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassProgressBar
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassStepperStyle
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar

/**
 * Galería del sistema de diseño: muestra cada componente en sus variantes para verificar a ojo el
 * tema, el contraste y el escalado de fuente. No es una pantalla de funcionalidad.
 */
@Composable
fun DesignSystemGallery(onClose: () -> Unit) {
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.gallery_title),
                action = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.gallery_close),
                        onClick = onClose,
                    )
                },
            )
        },
    ) {
        TypographySection()
        ButtonsSection()
        DestructiveButtonSection()
        CardsSection()
        ChipsSection()
        NumericSection()
        FormSection()
        FeedbackSection()
        DialogSection()
        BottomNavSection()
    }
}

@Composable
private fun Section(@StringRes titleRes: Int, content: @Composable ColumnScope.() -> Unit) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun TypographySection() {
    val colors = GlasserTheme.colors
    Section(R.string.gallery_section_typography) {
        GlassNumeralDisplay(text = stringResource(R.string.gallery_rest_time))
        Text(
            text = stringResource(R.string.gallery_greeting),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.gallery_exercise_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.gallery_card_title),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.gallery_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.gallery_caption),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun ButtonsSection() {
    Section(R.string.gallery_section_buttons) {
        GlassPrimaryButton(
            text = stringResource(R.string.gallery_button_primary),
            onClick = {},
            icon = R.drawable.ic_plus,
        )
        GlassPrimaryButton(
            text = stringResource(R.string.gallery_button_primary_disabled),
            onClick = {},
            enabled = false,
        )
        GlassPrimaryButton(
            text = stringResource(R.string.gallery_button_primary_loading),
            onClick = {},
            loading = true,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassCompactButton(text = stringResource(R.string.gallery_button_compact), onClick = {})
            GlassCompactButton(
                text = stringResource(R.string.gallery_button_compact),
                onClick = {},
                enabled = false,
            )
            GlassTextButton(
                text = stringResource(R.string.gallery_button_text),
                onClick = {},
                showChevron = true,
            )
            GlassTextButton(
                text = stringResource(R.string.gallery_button_text_accent),
                onClick = {},
                tone = GlassTextButtonTone.Accent,
            )
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.gallery_icon_close_description),
                onClick = {},
            )
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.gallery_icon_close_description),
                onClick = {},
                compact = true,
            )
        }
    }
}

@Composable
private fun CardsSection() {
    val labels = mapOf(
        GlassCardVariant.Normal to R.string.gallery_card_normal,
        GlassCardVariant.Active to R.string.gallery_card_active,
        GlassCardVariant.Completed to R.string.gallery_card_completed,
        GlassCardVariant.Pending to R.string.gallery_card_pending,
        GlassCardVariant.Small to R.string.gallery_card_small,
    )
    Section(R.string.gallery_section_cards) {
        GlassCardVariant.entries.forEach { variant ->
            GlassCard(modifier = Modifier.fillMaxWidth(), variant = variant) {
                Text(
                    text = stringResource(labels.getValue(variant)),
                    style = MaterialTheme.typography.titleSmall,
                    color = GlasserTheme.colors.textPrimary,
                )
                if (variant != GlassCardVariant.Small) {
                    Text(
                        text = stringResource(R.string.gallery_caption),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlasserTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChipsSection() {
    var level by rememberSaveable { mutableStateOf(1) }
    val levels = listOf(
        R.string.gallery_level_beginner,
        R.string.gallery_level_intermediate,
        R.string.gallery_level_advanced,
    )
    Section(R.string.gallery_section_chips) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassStatusChip(text = stringResource(R.string.gallery_chip_pending))
            GlassStatusChip(
                text = stringResource(R.string.gallery_chip_loaded),
                tone = GlassStatusTone.Positive,
                icon = R.drawable.ic_check,
            )
            GlassStatusChip(text = stringResource(R.string.gallery_chip_active), tone = GlassStatusTone.Info)
        }
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            levels.forEachIndexed { index, labelRes ->
                GlassSelectionChip(
                    text = stringResource(labelRes),
                    selected = level == index,
                    onClick = { level = index },
                )
            }
        }
    }
}

@Composable
private fun NumericSection() {
    var weight by rememberSaveable { mutableStateOf("80") }
    var reps by rememberSaveable { mutableStateOf("8") }
    var repsStepper by rememberSaveable { mutableDoubleStateOf(8.0) }
    var days by rememberSaveable { mutableDoubleStateOf(4.0) }
    val repsInvalid = reps.isNotEmpty() && reps.toIntOrNull() == null

    Section(R.string.gallery_section_numeric) {
        GlassNumericField(
            value = weight,
            onValueChange = { weight = it },
            label = stringResource(R.string.gallery_field_weight),
            unit = stringResource(R.string.gallery_field_weight_unit),
            onCard = false,
            modifier = Modifier.fillMaxWidth(),
        )
        GlassNumericField(
            value = reps,
            onValueChange = { reps = it },
            label = stringResource(R.string.gallery_field_reps),
            keyboardType = KeyboardType.Number,
            errorMessage = if (repsInvalid) stringResource(R.string.gallery_numeric_error) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        GlassStepper(
            value = repsStepper,
            onValueChange = { repsStepper = it },
            valueText = repsStepper.toInt().toString(),
            valueDescription = stringResource(R.string.gallery_stepper_reps_value, repsStepper.toInt()),
            decreaseLabel = stringResource(R.string.gallery_stepper_reps_decrease),
            increaseLabel = stringResource(R.string.gallery_stepper_reps_increase),
            min = 1.0,
            max = 30.0,
        )
        GlassStepper(
            value = days,
            onValueChange = { days = it },
            valueText = days.toInt().toString(),
            valueDescription = stringResource(R.string.gallery_stepper_days_value, days.toInt()),
            decreaseLabel = stringResource(R.string.gallery_stepper_days_decrease),
            increaseLabel = stringResource(R.string.gallery_stepper_days_increase),
            unit = stringResource(R.string.gallery_stepper_days_unit),
            min = 1.0,
            max = 7.0,
            style = GlassStepperStyle.Pill,
        )
    }
}

@Composable
private fun FormSection() {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("tomas@") }
    var password by rememberSaveable { mutableStateOf("") }

    Section(R.string.gallery_section_form) {
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.gallery_form_name),
            hint = stringResource(R.string.gallery_form_name_hint),
            modifier = Modifier.fillMaxWidth(),
        )
        GlassTextField(
            value = email,
            onValueChange = { email = it },
            label = stringResource(R.string.gallery_form_email),
            keyboardType = KeyboardType.Email,
            helperText = stringResource(R.string.gallery_form_email_help),
            errorMessage = if (email.contains('@') && !email.substringAfter('@').contains('.')) {
                stringResource(R.string.gallery_form_email_error)
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        GlassTextField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(R.string.gallery_form_password),
            isPassword = true,
            imeAction = ImeAction.Done,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DestructiveButtonSection() {
    Section(R.string.gallery_section_destructive_button) {
        GlassDestructiveButton(
            text = stringResource(R.string.gallery_button_destructive),
            onClick = {},
            icon = R.drawable.ic_trash,
        )
        GlassDestructiveButton(
            text = stringResource(R.string.gallery_button_destructive),
            onClick = {},
            enabled = false,
        )
    }
}

@Composable
private fun DialogSection() {
    var mostrar by rememberSaveable { mutableStateOf(false) }
    Section(R.string.gallery_section_dialog) {
        GlassCompactButton(
            text = stringResource(R.string.gallery_button_open_dialog),
            onClick = { mostrar = true },
        )
    }
    if (mostrar) {
        GlassDialog(
            onDismiss = { mostrar = false },
            titulo = stringResource(R.string.gallery_dialog_title),
            contenido = {
                Text(
                    text = stringResource(R.string.gallery_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlasserTheme.colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.gallery_dialog_cancel), onClick = { mostrar = false })
                GlassDestructiveButton(
                    text = stringResource(R.string.gallery_button_destructive),
                    onClick = { mostrar = false },
                    modifier = Modifier,
                )
            },
        )
    }
}

@Composable
private fun FeedbackSection() {
    Section(R.string.gallery_section_feedback) {
        GlassErrorBanner(message = stringResource(R.string.gallery_banner_error))
        GlassProgressBar(
            progress = 0.25f,
            stateDescription = stringResource(R.string.gallery_progress_description),
        )
        GlassProgressBar(
            progress = 0f,
            stateDescription = stringResource(R.string.gallery_progress_empty_description),
            height = 7.dp,
        )
    }
}

@Composable
private fun BottomNavSection() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val destinations = listOf(
        GlassNavDestination(stringResource(R.string.alumno_nav_hoy), R.drawable.ic_house),
        GlassNavDestination(stringResource(R.string.alumno_nav_entrenar), R.drawable.ic_dumbbell),
    )
    Section(R.string.gallery_section_bottom_nav) {
        GlassBottomNav(destinations = destinations, selectedIndex = selected, onSelect = { selected = it })
    }
}

@Preview(name = "Galería", widthDp = 360, heightDp = 1400)
@Composable
private fun DesignSystemGalleryPreview() {
    GlasserTheme { DesignSystemGallery(onClose = {}) }
}
