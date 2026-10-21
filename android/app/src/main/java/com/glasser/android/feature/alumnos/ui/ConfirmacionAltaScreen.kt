package com.glasser.android.feature.alumnos.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import java.time.Instant
import kotlinx.coroutines.launch

/**
 * Pantalla 2B: muestra la contraseña provisoria generada por el backend, una única vez.
 * No tiene ViewModel propio: lee el [AltaAlumnoResult] del [AltaAlumnoViewModel] que se comparte
 * desde el BackStackEntry de AltaAlumno.
 */
@Composable
fun ConfirmacionAltaScreen(
    onListo: () -> Unit,
    altaAlumnoViewModel: AltaAlumnoViewModel,
) {
    val resultado = altaAlumnoViewModel.altaExitosa() ?: return
    ConfirmacionAltaContent(
        resultado = resultado,
        onListo = onListo,
    )
}

@Composable
fun ConfirmacionAltaContent(
    resultado: AltaAlumnoResult,
    onListo: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val mensajeCopiado = stringResource(R.string.alumnos_confirmacion_copiado)

    // contentDescription para TalkBack: cada carácter separado por espacio
    val passwordCd = resultado.passwordProvisoria
        .map { char ->
            when {
                char == '-' -> "guion"
                char.isDigit() -> char.toString()
                else -> char.toString()
            }
        }
        .joinToString(" ")

    GlassScreen(
        topBar = {
            GlassTopBar(title = stringResource(R.string.alumnos_confirmacion_titulo))
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = GlassSpacing.MaxContentWidth)
                    .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.l),
            ) {
                GlassPrimaryButton(
                    text = stringResource(R.string.alumnos_confirmacion_listo),
                    onClick = onListo,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.l))
        Text(
            text = stringResource(R.string.alumnos_confirmacion_cuerpo, resultado.alumno.nombre),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.alumnos_confirmacion_label_email),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
            Text(
                text = resultado.alumno.email,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(GlassSpacing.l))
            Text(
                text = stringResource(R.string.alumnos_confirmacion_label_password),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
            Text(
                text = resultado.passwordProvisoria,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                ),
                color = colors.textPrimary,
                modifier = Modifier.semantics {
                    contentDescription = passwordCd
                },
            )
        }
        val textoCompartir = stringResource(
            R.string.alumnos_confirmacion_compartir_texto,
            resultado.alumno.nombre,
            resultado.alumno.email,
            resultado.passwordProvisoria,
        )
        Spacer(Modifier.height(GlassSpacing.l))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            GlassCompactButton(
                text = stringResource(R.string.alumnos_confirmacion_copiar),
                onClick = {
                    copiarAlPortapapeles(context, resultado.passwordProvisoria)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch { snackbarHostState.showSnackbar(mensajeCopiado) }
                },
            )
            GlassCompactButton(
                text = stringResource(R.string.alumnos_confirmacion_compartir),
                onClick = { compartir(context = context, textoTemplate = textoCompartir) },
            )
        }
        Spacer(Modifier.height(GlassSpacing.l))
        Text(
            text = stringResource(R.string.alumnos_confirmacion_nota, resultado.alumno.nombre),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
        SnackbarHost(hostState = snackbarHostState)
    }
}

/**
 * Copia la contraseña al portapapeles marcándola como sensible en API >= 33 (Android 13)
 * para que no aparezca en el preview del portapapeles del sistema.
 * En API < 33 se copia igual, sin la marca (no hay alternativa disponible en la plataforma).
 *
 * Decisión: no registrada en docs/decisiones.md (pendiente para el orquestador).
 * Se usa ClipDescription.EXTRA_IS_SENSITIVE para ocultarla del tile de portapapeles en API >= 33.
 */
private fun copiarAlPortapapeles(context: Context, password: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("contraseña", password)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

private fun compartir(
    context: Context,
    textoTemplate: String,
) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, textoTemplate)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

@Preview(name = "Confirmación de alta", widthDp = 360, heightDp = 640)
@Composable
private fun ConfirmacionPreview() {
    GlasserTheme {
        ConfirmacionAltaContent(
            resultado = AltaAlumnoResult(
                alumno = Alumno(
                    id = "1",
                    nombre = "Julia Pérez",
                    email = "julia@mail.com",
                    estado = EstadoAlumno.INVITADO,
                    restriccionesSalud = null,
                    consentimientoEn = null,
                    creadoEn = Instant.now(),
                ),
                passwordProvisoria = "7k2-Lm9-Pz4",
            ),
            onListo = {},
        )
    }
}
