package com.glasser.android.feature.perfil.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.ui.BarraDeNavegacionAlumno
import com.glasser.android.feature.entrenamiento.ui.DestinoAlumno
import java.io.File
import kotlinx.coroutines.launch

/** Authority del `FileProvider` de la app (manifest); la carpeta de exportaciones está declarada en `progreso_file_paths.xml`. */
private const val AUTORIDAD_DEL_PROVIDER = "progreso.fileprovider"

/**
 * Perfil del alumno (docs/diseno/perfil.md): exportar sus datos, cerrar sesión y eliminar la cuenta. Es estático y
 * no espera a la red. [onIrAHoy], [onIrAEntrenar], [onIrANutricion] y [onIrAProgreso] cambian de pestaña. Cuando la
 * exportación está lista abre la hoja de compartir del sistema; el archivo sale del caché privado de la app, nunca a la
 * galería ni a Descargas.
 */
@Composable
fun PerfilScreen(
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    viewModel: PerfilViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val contexto = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val errorAlCerrarSesion = stringResource(R.string.entrenamiento_logout_error)
    val tituloDeCompartir = stringResource(R.string.perfil_exportar_compartir_titulo)

    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is EventoDePerfil.CompartirExportacion -> {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    if (!contexto.compartir(evento.archivo, tituloDeCompartir)) viewModel.onNoSePudoCompartir()
                }
                EventoDePerfil.ErrorAlCerrarSesion -> launch { snackbarHostState.showSnackbar(errorAlCerrarSesion) }
            }
        }
    }

    PerfilContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAHoy = onIrAHoy,
        onIrAEntrenar = onIrAEntrenar,
        onIrANutricion = onIrANutricion,
        onIrAProgreso = onIrAProgreso,
        onExportar = viewModel::onExportar,
        onCerrarSesion = viewModel::onCerrarSesion,
        onCancelarCierreDeSesion = viewModel::onCancelarCierreDeSesion,
        onConfirmarCierreDeSesion = viewModel::onConfirmarCierreDeSesion,
        onEliminarCuenta = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.onEliminarCuenta()
        },
        onCancelarEliminacion = viewModel::onCancelarEliminacion,
        onConfirmarEliminacion = viewModel::onConfirmarEliminacion,
    )
}

@Composable
fun PerfilContent(
    state: PerfilUiState,
    snackbarHostState: SnackbarHostState,
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onExportar: () -> Unit,
    onCerrarSesion: () -> Unit,
    onCancelarCierreDeSesion: () -> Unit,
    onConfirmarCierreDeSesion: () -> Unit,
    onEliminarCuenta: () -> Unit,
    onCancelarEliminacion: () -> Unit,
    onConfirmarEliminacion: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val habilitadas = state.filasHabilitadas
    val preparando = state.exportacion == EstadoDeExportacion.Preparando

    GlassScreen(
        topBar = { GlassTopBar(title = stringResource(R.string.perfil_titulo)) },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.PERFIL,
                    onIrAHoy = onIrAHoy,
                    onIrAEntrenar = onIrAEntrenar,
                    onIrANutricion = onIrANutricion,
                    onIrAProgreso = onIrAProgreso,
                    onIrAPerfil = {},
                )
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        state.nombre?.let { nombre ->
            Text(text = nombre, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        state.email?.let { email ->
            Text(text = email, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.height(GlassSpacing.l))

        AvisoDeExportacion(estado = state.exportacion, onReintentar = onExportar)

        FilaDePerfil(
            titulo = stringResource(if (preparando) R.string.perfil_exportar_cargando else R.string.perfil_exportar_titulo),
            detalle = if (preparando) null else stringResource(R.string.perfil_exportar_detalle),
            nota = if (!preparando && state.envio.registrosSinEnviar > 0) stringResource(R.string.perfil_exportar_pendientes) else null,
            icono = R.drawable.ic_share,
            cargando = preparando,
            enabled = habilitadas,
            onClick = onExportar,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        FilaDePerfil(
            titulo = stringResource(R.string.perfil_cerrar_sesion_titulo),
            detalle = null,
            icono = R.drawable.ic_log_out,
            enabled = habilitadas,
            onClick = onCerrarSesion,
        )
        Spacer(Modifier.height(GlassSpacing.l))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        FilaDePerfil(
            titulo = stringResource(R.string.perfil_eliminar_titulo),
            detalle = stringResource(R.string.perfil_eliminar_detalle),
            icono = R.drawable.ic_trash,
            destructiva = true,
            enabled = habilitadas,
            onClick = onEliminarCuenta,
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    (state.cierre as? EstadoDeCierre.Preguntando)?.let { cierre ->
        DialogoCerrarSesion(
            envio = state.envio,
            hayEntrenamientoEnCurso = state.hayEntrenamientoEnCurso,
            sinConexion = cierre.sinConexion,
            onCancelar = onCancelarCierreDeSesion,
            onConfirmar = onConfirmarCierreDeSesion,
        )
    }
    (state.eliminacion as? EstadoDeEliminacion.Abierta)?.let { abierta ->
        DialogoEliminarCuenta(
            estado = abierta,
            envio = state.envio,
            onCancelar = onCancelarEliminacion,
            onConfirmar = onConfirmarEliminacion,
        )
    }
}

/** El error de exportar, arriba de las filas y con "Reintentar"; las filas quedan habilitadas. */
@Composable
private fun AvisoDeExportacion(estado: EstadoDeExportacion, onReintentar: () -> Unit) {
    val (mensaje, icono) = when (estado) {
        EstadoDeExportacion.ConError -> R.string.perfil_exportar_error to R.drawable.ic_alert
        EstadoDeExportacion.SinConexion -> R.string.perfil_exportar_sin_conexion to R.drawable.ic_cloud_off
        EstadoDeExportacion.Reposo, EstadoDeExportacion.Preparando -> return
    }
    GlassErrorBanner(message = stringResource(mensaje), icon = icono)
    GlassTextButton(
        text = stringResource(R.string.perfil_reintentar),
        onClick = onReintentar,
        tone = GlassTextButtonTone.Accent,
    )
    Spacer(Modifier.height(GlassSpacing.s))
}

/**
 * Una acción de Perfil: fila de ancho completo, de 56 dp como mínimo, que crece con la fuente. Es un solo foco para
 * TalkBack (título y detalle juntos). [destructiva] pinta el texto y el ícono en `onErrorContainer` sobre
 * `errorContainer`, el par del tema que llega a contraste AA: el color `error` sobre el degradé no llega a 4,5:1. Con
 * [cargando] la fila muestra un spinner y "Cargando" para TalkBack.
 */
@Composable
private fun FilaDePerfil(
    titulo: String,
    detalle: String?,
    @DrawableRes icono: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    nota: String? = null,
    cargando: Boolean = false,
    destructiva: Boolean = false,
) {
    val colors = GlasserTheme.colors
    val colorDeTitulo = if (destructiva) MaterialTheme.colorScheme.onErrorContainer else colors.textPrimary
    val colorDeDetalle = if (destructiva) MaterialTheme.colorScheme.onErrorContainer else colors.textSecondary
    val descripcionDeCarga = stringResource(R.string.state_loading)
    val atenuada = !enabled && !cargando
    val filaModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .alpha(if (atenuada) 0.6f else 1f)
        .semantics { if (cargando) stateDescription = descripcionDeCarga }
    val contenido: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cargando) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            } else {
                GlassIcon(icon = icono, tint = colorDeTitulo, size = 24.dp)
            }
            Spacer(Modifier.width(GlassSpacing.m))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = titulo, style = MaterialTheme.typography.titleSmall, color = colorDeTitulo)
                detalle?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = colorDeDetalle) }
                nota?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = colorDeDetalle) }
            }
            if (!cargando) {
                Spacer(Modifier.width(GlassSpacing.s))
                GlassIcon(icon = R.drawable.ic_chevron_right, tint = colorDeDetalle, size = 20.dp)
            }
        }
    }
    if (destructiva) {
        Box(
            modifier = filaModifier
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.errorContainer)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {}
                .padding(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { contenido() }
    } else {
        GlassCard(modifier = filaModifier, onClick = onClick, enabled = enabled) { contenido() }
    }
}

/**
 * Abre la hoja de compartir del sistema con [archivo] (`application/json`) por el `FileProvider` de la app, con permiso de
 * solo lectura. Devuelve `false` si no hay ninguna app que lo reciba.
 */
private fun Context.compartir(archivo: File, titulo: String): Boolean {
    val uri = FileProvider.getUriForFile(this, "$packageName.$AUTORIDAD_DEL_PROVIDER", archivo)
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        startActivity(Intent.createChooser(envio, titulo))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Preview(name = "Perfil", widthDp = 360, heightDp = 640)
@Composable
private fun PerfilPreview() {
    GlasserTheme {
        PerfilContent(
            state = PerfilUiState(nombre = "Tomás Medina", email = "tomas@mail.com", envio = EstadoDeEnvio(2, false, 0)),
            snackbarHostState = SnackbarHostState(),
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onExportar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
            onEliminarCuenta = {},
            onCancelarEliminacion = {},
            onConfirmarEliminacion = {},
        )
    }
}

@Preview(name = "Perfil sin conexión al exportar", widthDp = 360, heightDp = 640)
@Composable
private fun PerfilSinConexionPreview() {
    GlasserTheme {
        PerfilContent(
            state = PerfilUiState(exportacion = EstadoDeExportacion.SinConexion),
            snackbarHostState = SnackbarHostState(),
            onIrAHoy = {},
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onExportar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
            onEliminarCuenta = {},
            onCancelarEliminacion = {},
            onConfirmarEliminacion = {},
        )
    }
}
