package com.glasser.android.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * Campo de texto de formulario: etiqueta arriba, caja clara de 12 dp de radio y ayuda o error
 * debajo. Con [isPassword] suma el botón de ojo para mostrar u ocultar. El foco dibuja un anillo
 * lima por fuera; el error, un anillo `errorContainer` más el [GlassErrorBanner] compacto.
 * Usá `ImeAction.Next` entre campos y `Done` en el último. [onDone] es opcional: se dispara al
 * tocar `Done` en el teclado (por ejemplo, para enviar un formulario); si se omite, `Done` solo
 * cierra el teclado, como antes. Con [assertiveError] el mensaje de error se anuncia de inmediato.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    helperText: String? = null,
    errorMessage: String? = null,
    enabled: Boolean = true,
    @DrawableRes leadingIcon: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    onDone: (() -> Unit)? = null,
    assertiveError: Boolean = false,
) {
    val colors = GlasserTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val isError = errorMessage != null
    val textColor = if (enabled) colors.formFieldText else colors.textDisabled

    Column(modifier = modifier) {
        // El nombre del campo lo anuncia el propio campo (contentDescription): la etiqueta visible no se repite.
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .clearAndSetSemantics {},
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .glassFocusRing(
                    visible = focused || isError,
                    shape = shape,
                    color = if (isError) scheme.errorContainer else scheme.primary,
                    gap = 0.dp,
                )
                .heightIn(min = 48.dp)
                .background(if (enabled) colors.formFieldFill else colors.disabledFill, shape)
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                GlassIcon(
                    icon = leadingIcon,
                    tint = if (enabled) colors.formFieldHint else colors.textDisabled,
                    size = 20.dp,
                )
                Spacer(Modifier.width(8.dp))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
                    .semantics {
                        contentDescription = label
                        if (errorMessage != null) error(errorMessage)
                    },
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                cursorBrush = SolidColor(colors.formFieldText),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
                    imeAction = imeAction,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onDone?.invoke() ?: defaultKeyboardAction(ImeAction.Done) },
                    onSearch = { onDone?.invoke() ?: defaultKeyboardAction(ImeAction.Search) },
                ),
                singleLine = singleLine,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                interactionSource = interactionSource,
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isEmpty() && hint != null) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (enabled) colors.formFieldHint else colors.textDisabled,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (isPassword) {
                val toggleLabel = stringResource(
                    if (passwordVisible) R.string.password_hide else R.string.password_show,
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(shape)
                        .clickable(
                            indication = ripple(color = colors.formFieldText),
                            interactionSource = remember { MutableInteractionSource() },
                            enabled = enabled,
                            role = Role.Button,
                            onClick = { passwordVisible = !passwordVisible },
                        )
                        .semantics { contentDescription = toggleLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    GlassIcon(
                        icon = if (passwordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        tint = textColor,
                        size = 24.dp,
                    )
                }
            }
        }
        if (errorMessage != null) {
            GlassErrorBanner(
                message = errorMessage,
                compact = true,
                assertive = assertiveError,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else if (helperText != null) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Preview(name = "Campo de texto", widthDp = 360)
@Composable
private fun GlassTextFieldPreview() {
    GlassPreviewSurface {
        GlassTextField(value = "", onValueChange = {}, label = "Nombre", hint = "Cómo se llama tu alumno")
        GlassTextField(
            value = "tomas@mail.com",
            onValueChange = {},
            label = "Email",
            keyboardType = KeyboardType.Email,
            helperText = "Le mandamos la invitación acá.",
        )
        GlassTextField(value = "secreto", onValueChange = {}, label = "Contraseña", isPassword = true)
        GlassTextField(
            value = "tomas@",
            onValueChange = {},
            label = "Email",
            errorMessage = "Revisá el formato del email",
        )
        GlassTextField(value = "No editable", onValueChange = {}, label = "Nombre", enabled = false)
    }
}
