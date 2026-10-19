package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Campo numérico grande para registrar carga o repeticiones. Al tomar el foco selecciona todo el
 * valor para sobrescribir de una. [errorMessage] no nulo lo pone en estado de error y muestra
 * el mensaje en un [GlassErrorBanner] compacto. Con [onCard] en false (sobre el degradé pelado) la
 * etiqueta pasa a `textPrimary` para sostener el contraste.
 */
@Composable
fun GlassNumericField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    enabled: Boolean = true,
    errorMessage: String? = null,
    onCard: Boolean = true,
) {
    val colors = GlasserTheme.colors
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    var fieldValue by remember { mutableStateOf(TextFieldValue(value)) }
    if (fieldValue.text != value) fieldValue = fieldValue.copy(text = value)

    val isError = errorMessage != null
    val borderColor = when {
        isError -> scheme.error
        focused -> scheme.primary
        else -> scheme.outline
    }
    val labelColor = if (onCard) colors.textSecondary else colors.textPrimary

    Column(modifier = modifier) {
        BasicTextField(
            value = fieldValue,
            onValueChange = { new ->
                fieldValue = new
                if (new.text != value) onValueChange(new.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 82.dp)
                .widthIn(min = 96.dp)
                .background(if (enabled) colors.fieldFill else colors.disabledFill, MaterialTheme.shapes.small)
                .border(if (focused || isError) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.small)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        fieldValue = fieldValue.copy(selection = TextRange(0, fieldValue.text.length))
                    }
                }
                .semantics(mergeDescendants = true) {
                    if (errorMessage != null) error(errorMessage)
                },
            enabled = enabled,
            textStyle = GlasserTheme.typography.numeralLarge.copy(
                color = if (enabled) colors.textPrimary else colors.textDisabled,
            ),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(text = label, style = MaterialTheme.typography.labelSmall, color = labelColor)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (value.isEmpty()) {
                                Text(
                                    text = "0",
                                    style = GlasserTheme.typography.numeralLarge,
                                    color = colors.textDisabled,
                                )
                            }
                            innerTextField()
                        }
                        if (unit != null) {
                            Text(
                                text = unit,
                                style = MaterialTheme.typography.bodyMedium,
                                color = labelColor,
                                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                            )
                        }
                    }
                }
            },
        )
        if (errorMessage != null) {
            GlassErrorBanner(
                message = errorMessage,
                compact = true,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Preview(name = "Campo numérico", widthDp = 360)
@Composable
private fun GlassNumericFieldPreview() {
    GlassPreviewSurface {
        GlassNumericField(value = "80", onValueChange = {}, label = "Carga (kg)", unit = "kg", onCard = false)
        GlassNumericField(value = "", onValueChange = {}, label = "Repeticiones", keyboardType = KeyboardType.Number)
        GlassNumericField(
            value = "8x",
            onValueChange = {},
            label = "Repeticiones",
            errorMessage = "Ingresá un número válido",
        )
        GlassNumericField(value = "80", onValueChange = {}, label = "Carga (kg)", enabled = false)
    }
}
