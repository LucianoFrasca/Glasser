package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Desde esta escala de fuente "Cerrar sesión" sale de la barra superior y pasa al final del contenido
 * (3.9): la barra mide primero la acción y al título "Hoy" no le queda ancho.
 */
private const val ESCALA_DE_FUENTE_GRANDE = 1.5f

/** Cuántos ejercicios del día se listan en la tarjeta de Hoy antes de resumir con "y n más". */
private const val EJERCICIOS_VISIBLES = 3

/**
 * Pantalla Hoy del alumno: qué día le toca, el estado de sincronización y, provisoriamente hasta que
 * exista Perfil, el cierre de sesión. [onIrAEntrenar] cambia de pestaña. Todavía no tiene botón para
 * empezar: la sesión de entrenamiento llega en la parte 10b.
 */
@Composable
fun HoyScreen(
    onIrAEntrenar: () -> Unit,
    viewModel: InicioAlumnoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    AvisoPorSnackbar(
        eventos = viewModel.sinConexionAlRevisar,
        mensaje = stringResource(R.string.entrenamiento_snackbar_sin_conexion),
        snackbarHostState = snackbarHostState,
    )
    AvisoPorSnackbar(
        eventos = viewModel.errorAlCerrarSesion,
        mensaje = stringResource(R.string.entrenamiento_logout_error),
        snackbarHostState = snackbarHostState,
    )

    HoyContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAEntrenar = onIrAEntrenar,
        onReintentar = viewModel::onReintentar,
        onCerrarSesion = viewModel::onCerrarSesion,
        onCancelarCierreDeSesion = viewModel::onCancelarCierreDeSesion,
        onConfirmarCierreDeSesion = viewModel::onConfirmarCierreDeSesion,
    )
}

@Composable
fun HoyContent(
    state: InicioAlumnoUiState,
    snackbarHostState: SnackbarHostState,
    onIrAEntrenar: () -> Unit,
    onReintentar: () -> Unit,
    onCerrarSesion: () -> Unit,
    onCancelarCierreDeSesion: () -> Unit,
    onConfirmarCierreDeSesion: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val inicializando = state.rutina == EstadoRutinaAlumno.Inicializando
    val accionDeBarra: (@Composable () -> Unit)? = if (fuenteGrande) {
        null
    } else {
        { BotonCerrarSesion(enabled = !state.cerrandoSesion, onClick = onCerrarSesion) }
    }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.entrenamiento_hoy_titulo),
                action = accionDeBarra,
            )
        },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.HOY,
                    onIrAHoy = {},
                    onIrAEntrenar = onIrAEntrenar,
                )
            }
        },
        // Con rutina el contenido scrollea entero. Sin rutina, el mensaje ocupa el resto y scrollea él.
        scrollable = state.rutina is EstadoRutinaAlumno.ConRutina,
    ) {
        // Mientras Room no responde no se dibuja nada: ni saludo ni "Todo sincronizado" (3.6).
        if (!inicializando) {
            Spacer(Modifier.height(GlassSpacing.s))
            state.nombre?.let { nombre ->
                Text(
                    text = stringResource(R.string.entrenamiento_hoy_saludo, nombre),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(GlassSpacing.xs))
            }
            IndicadorDeSincronizacion(registros = state.registros, sinConexion = state.sinConexion)
            if (state.registros.conError > 0) {
                Spacer(Modifier.height(GlassSpacing.m))
                GlassErrorBanner(
                    message = pluralStringResource(
                        R.plurals.entrenamiento_sync_error,
                        state.registros.conError,
                        state.registros.conError,
                    ),
                )
            }
            Spacer(Modifier.height(GlassSpacing.l))
        }
        when (val rutina = state.rutina) {
            is EstadoRutinaAlumno.ConRutina -> {
                TarjetaDelDia(dia = rutina.diaSugerido, posicion = rutina.posicionDiaSugerido + 1)
                if (fuenteGrande) {
                    Spacer(Modifier.height(GlassSpacing.l))
                    BotonCerrarSesion(
                        enabled = !state.cerrandoSesion,
                        onClick = onCerrarSesion,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                Spacer(Modifier.height(GlassSpacing.xxl))
            }
            else -> EstadoSinRutina(
                estado = rutina,
                revisando = state.revisando,
                onReintentar = onReintentar,
                alFinal = {
                    if (fuenteGrande) {
                        Spacer(Modifier.height(GlassSpacing.l))
                        BotonCerrarSesion(enabled = !state.cerrandoSesion, onClick = onCerrarSesion)
                    }
                },
            )
        }
    }

    if (state.confirmandoCierre) {
        DialogoCerrarSesion(
            hayPendientes = state.registros.pendientes > 0,
            sinConexion = state.cierreSinConexion,
            onCancelar = onCancelarCierreDeSesion,
            onConfirmar = onConfirmarCierreDeSesion,
        )
    }
}

@Composable
private fun BotonCerrarSesion(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassTextButton(
        text = stringResource(R.string.entrenamiento_hoy_cerrar_sesion),
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * Una línea discreta con el estado de sincronización (docs/diseno/entrenamiento.md 0.5): siempre
 * con texto, sin color como único portador. Si solo hay registros rechazados no dice nada: lo dice
 * el banner de error. Mientras la cola no distinga tipos (D-59, D-64) no cuenta registros: dice solo
 * que hay datos sin enviar.
 */
@Composable
private fun IndicadorDeSincronizacion(registros: RegistrosSinSincronizar, sinConexion: Boolean) {
    val pendientes = registros.pendientes
    val texto = when {
        sinConexion && pendientes > 0 -> stringResource(R.string.entrenamiento_sync_sin_conexion_pendientes)
        sinConexion -> stringResource(R.string.entrenamiento_sync_sin_conexion)
        pendientes > 0 -> stringResource(R.string.entrenamiento_sync_pendientes)
        registros.conError == 0 -> stringResource(R.string.entrenamiento_sync_ok)
        else -> return
    }
    val sincronizado = !sinConexion && registros.total == 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (sincronizado) {
            GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 16.dp)
            Spacer(Modifier.width(GlassSpacing.xs))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.bodySmall,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

/** La tarjeta "Te toca": el día sugerido con sus primeros ejercicios. Un solo foco para TalkBack. */
@Composable
private fun TarjetaDelDia(dia: DiaDeRutina, posicion: Int) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val ejercicios = dia.ejercicios
    val visibles = ejercicios.take(EJERCICIOS_VISIBLES)
    val restantes = ejercicios.size - visibles.size
    val cantidad = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, ejercicios.size, ejercicios.size)
    val nombresHablados = visibles.map { it.nombre }
    val enumeracion = when {
        restantes > 0 -> resources.getString(
            R.string.entrenamiento_lista_mas,
            nombresHablados.joinToString(", "),
            resources.getString(R.string.entrenamiento_hoy_y_mas, restantes),
        )
        nombresHablados.size >= 2 -> resources.getString(
            R.string.entrenamiento_lista_y,
            nombresHablados.dropLast(1).joinToString(", "),
            nombresHablados.last(),
        )
        else -> nombresHablados.joinToString(", ")
    }
    val descripcion = resources.getString(
        R.string.entrenamiento_hoy_tarjeta_cd,
        resources.diaHablado(posicion, dia.nombre),
        cantidad,
        enumeracion,
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_te_toca),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = etiquetaDia(posicion, dia.nombre),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
        )
        Text(
            text = cantidad,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            visibles.forEach { ejercicio ->
                Text(
                    text = stringResource(
                        R.string.entrenamiento_hoy_ejercicio,
                        ejercicio.nombre,
                        ejercicio.series,
                        resources.repeticionesCorto(ejercicio.repeticionesMin, ejercicio.repeticionesMax),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            if (restantes > 0) {
                Text(
                    text = stringResource(R.string.entrenamiento_hoy_y_mas, restantes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/**
 * Confirmación de cierre de sesión (0.7). Siempre se pregunta, porque volver a entrar necesita red.
 * No hay opción de descartar: los registros sin enviar quedan en el celular. "Cancelar" es la salida
 * segura y recibe el foco inicial.
 */
@Composable
private fun DialogoCerrarSesion(
    hayPendientes: Boolean,
    sinConexion: Boolean,
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.entrenamiento_logout_titulo),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                Parrafo(stringResource(R.string.entrenamiento_logout_siempre), colors.textSecondary)
                if (sinConexion) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_sin_conexion), colors.textSecondary)
                }
                if (hayPendientes) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_pendientes), colors.textSecondary)
                }
            }
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_cancelar),
                onClick = onCancelar,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_confirmar),
                onClick = onConfirmar,
            )
        },
    )
}

@Composable
private fun Parrafo(texto: String, color: Color) {
    Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Preview(name = "Hoy — con rutina", widthDp = 360, heightDp = 640)
@Composable
private fun HoyConRutinaPreview() {
    GlasserTheme {
        HoyContent(
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — sin rutina, con registros sin enviar", widthDp = 360, heightDp = 640)
@Composable
private fun HoySinRutinaPreview() {
    GlasserTheme {
        HoyContent(
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.SinRutina,
                sinConexion = true,
                registros = RegistrosSinSincronizar(pendientes = 2, conError = 1),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — con rutina, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun HoyConRutinaFuenteGrandePreview() {
    GlasserTheme {
        HoyContent(
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — sin rutina, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun HoySinRutinaFuenteGrandePreview() {
    GlasserTheme {
        HoyContent(
            state = InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.SinRutina),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}
