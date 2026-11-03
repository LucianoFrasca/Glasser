package com.glasser.android.feature.alumnos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import com.glasser.android.feature.engagement.ui.EntradaEngagementViewModel
import com.glasser.android.feature.engagement.ui.EntradasDeEngagement
import com.glasser.android.feature.nutricion.ui.EntradaAlimentacion
import com.glasser.android.feature.nutricion.ui.EntradaPlanAlimentacionViewModel
import com.glasser.android.feature.nutricion.ui.TarjetaDeAlimentacion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es"))

@Composable
fun DetalleAlumnoScreen(
    onVolver: () -> Unit,
    onAbrirRutina: () -> Unit,
    onAbrirPlanAlimentacion: () -> Unit,
    onAbrirAlertas: () -> Unit,
    onAbrirResumen: () -> Unit,
    alumnoSeleccionadoViewModel: AlumnoSeleccionadoViewModel,
    viewModel: DetalleAlumnoViewModel = hiltViewModel(),
    entradaPlanViewModel: EntradaPlanAlimentacionViewModel = hiltViewModel(),
    entradaEngagementViewModel: EntradaEngagementViewModel = hiltViewModel(),
) {
    // Conecta el ViewModel con el que guarda el alumnoId seleccionado en el NavHost
    LaunchedEffect(alumnoSeleccionadoViewModel) {
        viewModel.iniciarConAlumnoSeleccionado(alumnoSeleccionadoViewModel)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val entradaAlimentacion by entradaPlanViewModel.estado.collectAsStateWithLifecycle()
    val alumnoId = uiState.alumno?.id
    val alertasAbiertas by entradaEngagementViewModel.alertasAbiertas.collectAsStateWithLifecycle()
    LaunchedEffect(alumnoId) { alumnoId?.let(entradaEngagementViewModel::iniciar) }
    // Al abrir el detalle y al volver del constructor, el botón se ajusta a si hay plan o no.
    LifecycleResumeEffect(alumnoId) {
        alumnoId?.let(entradaPlanViewModel::actualizar)
        onPauseOrDispose {}
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val mensajePausado = stringResource(R.string.alumnos_detalle_snackbar_pausado)
    val mensajeReactivado = stringResource(R.string.alumnos_detalle_snackbar_reactivado)

    LaunchedEffect(Unit) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is DetalleAlumnoEvento.VolvioAlListado -> onVolver()
                is DetalleAlumnoEvento.MostrarSnackbar -> snackbarHostState.showSnackbar(evento.mensaje)
            }
        }
    }

    DetalleAlumnoContent(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onAbrirRutina = onAbrirRutina,
        alimentacion = entradaAlimentacion,
        onAbrirPlanAlimentacion = onAbrirPlanAlimentacion,
        alertasAbiertas = alertasAbiertas,
        onAbrirAlertas = onAbrirAlertas,
        onAbrirResumen = onAbrirResumen,
        onRestriccionesChange = viewModel::onRestriccionesChange,
        onGuardar = viewModel::onGuardar,
        onPausar = { viewModel.onPausar(mensajePausado) },
        onReactivar = { viewModel.onReactivar(mensajeReactivado) },
        onAbrirDialogoBaja = viewModel::onAbrirDialogoBaja,
        onCerrarDialogoBaja = viewModel::onCerrarDialogoBaja,
        onConfirmaBajaChange = viewModel::onConfirmaBajaChange,
        onConfirmarBaja = viewModel::onConfirmarBaja,
    )
}

@Composable
fun DetalleAlumnoContent(
    state: DetalleAlumnoUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onAbrirRutina: () -> Unit,
    onRestriccionesChange: (String) -> Unit,
    onGuardar: () -> Unit,
    onPausar: () -> Unit,
    onReactivar: () -> Unit,
    onAbrirDialogoBaja: () -> Unit,
    onCerrarDialogoBaja: () -> Unit,
    onConfirmaBajaChange: (Boolean) -> Unit,
    onConfirmarBaja: () -> Unit,
    alimentacion: EntradaAlimentacion = EntradaAlimentacion.Desconocida,
    onAbrirPlanAlimentacion: () -> Unit = {},
    alertasAbiertas: Int? = null,
    onAbrirAlertas: () -> Unit = {},
    onAbrirResumen: () -> Unit = {},
) {
    val colors = GlasserTheme.colors
    val titulo = state.alumno?.nombre ?: stringResource(R.string.alumnos_detalle_campo_nombre_label)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = titulo,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.gallery_close),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = {
            SnackbarHost(hostState = snackbarHostState)
        },
    ) {
        when {
            state.cargando -> {
                Spacer(Modifier.height(GlassSpacing.xxxl))
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(40.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(GlassSpacing.l))
                Text(
                    text = stringResource(R.string.alumnos_detalle_cargando),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }

            state.error != null && state.alumno == null -> {
                Spacer(Modifier.height(GlassSpacing.xxxl))
                Text(
                    text = stringResource(R.string.alumnos_detalle_error_carga),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(GlassSpacing.l))
                GlassTextButton(
                    text = stringResource(R.string.alumnos_detalle_error_volver),
                    onClick = onVolver,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            state.alumno != null -> {
                val alumno = state.alumno
                val esDeBaja = alumno.estado == EstadoAlumno.BAJA

                Spacer(Modifier.height(GlassSpacing.l))

                // Estado + fecha
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                ) {
                    GlassStatusChip(text = alumno.estado.textoChip(), tone = alumno.estado.tono())
                    Text(
                        text = stringResource(
                            R.string.alumnos_detalle_desde,
                            alumno.creadoEn.formatearFecha(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }

                // Alertas y resumen semanal (engagement.md 4.5): solo de alumnos activos, que son los del tablero.
                if (alumno.estado == EstadoAlumno.ACTIVO) {
                    Spacer(Modifier.height(GlassSpacing.m))
                    EntradasDeEngagement(
                        alertasAbiertas = alertasAbiertas,
                        onAbrirAlertas = onAbrirAlertas,
                        onAbrirResumen = onAbrirResumen,
                    )
                }

                if (esDeBaja) {
                    Spacer(Modifier.height(GlassSpacing.l))
                    GlassErrorBanner(
                        message = stringResource(R.string.alumnos_detalle_baja_aviso),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(GlassSpacing.l))
                    Text(
                        text = stringResource(R.string.alumnos_detalle_campo_nombre_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = alumno.nombre,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(GlassSpacing.l))
                    Text(
                        text = stringResource(R.string.alumnos_detalle_campo_restricciones_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = alumno.restriccionesSalud ?: "—",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                } else {
                    Spacer(Modifier.height(GlassSpacing.l))

                    if (state.sinConexion) {
                        GlassErrorBanner(
                            message = stringResource(R.string.alumnos_detalle_sin_conexion),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(GlassSpacing.l))
                    }

                    if (state.errorGuardado != null) {
                        GlassErrorBanner(
                            message = stringResource(R.string.alumnos_detalle_error_guardado),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(GlassSpacing.l))
                    }

                    // El nombre es siempre de solo lectura
                    GlassTextField(
                        value = alumno.nombre,
                        onValueChange = {},
                        label = stringResource(R.string.alumnos_detalle_campo_nombre_label),
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(GlassSpacing.l))
                    GlassTextField(
                        value = state.restriccionesEditadas ?: (alumno.restriccionesSalud ?: ""),
                        onValueChange = onRestriccionesChange,
                        label = stringResource(R.string.alumnos_detalle_campo_restricciones_label),
                        singleLine = false,
                        enabled = !state.guardando,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Estado del consentimiento
                    Spacer(Modifier.height(GlassSpacing.s))
                    val consentimientoText = if (alumno.consentimientoEn != null) {
                        stringResource(
                            R.string.alumnos_detalle_consentimiento_aceptado,
                            alumno.consentimientoEn.formatearFecha(),
                        )
                    } else {
                        stringResource(R.string.alumnos_detalle_consentimiento_pendiente)
                    }
                    Text(
                        text = consentimientoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )

                    if (state.hayRestriccionesEditadas) {
                        Spacer(Modifier.height(GlassSpacing.l))
                        GlassPrimaryButton(
                            text = stringResource(R.string.alumnos_detalle_guardar),
                            onClick = onGuardar,
                            loading = state.guardando,
                            enabled = !state.sinConexion,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Entrada al constructor de rutinas (docs/diseno/rutinas.md 3.4); no aparece para BAJA.
                    Spacer(Modifier.height(GlassSpacing.xxl))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onAbrirRutina,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.rutinas_entrada_titulo),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.rutinas_entrada_subtitulo, alumno.nombre),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
                        }
                    }

                    // Entrada al constructor del plan de alimentación (docs/diseno/plan-alimentacion.md 3); no aparece para BAJA.
                    Spacer(Modifier.height(GlassSpacing.l))
                    TarjetaDeAlimentacion(
                        nombreAlumno = alumno.nombre,
                        entrada = alimentacion,
                        onAbrirPlan = onAbrirPlanAlimentacion,
                    )

                    Spacer(Modifier.height(GlassSpacing.xxl))
                    Text(
                        text = stringResource(R.string.alumnos_detalle_seccion_estado),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(GlassSpacing.s))

                    when (alumno.estado) {
                        EstadoAlumno.ACTIVO, EstadoAlumno.INVITADO -> {
                            GlassCompactButton(
                                text = stringResource(R.string.alumnos_detalle_pausar),
                                onClick = onPausar,
                                enabled = !state.sinConexion,
                            )
                        }
                        EstadoAlumno.PAUSADO -> {
                            GlassCompactButton(
                                text = stringResource(R.string.alumnos_detalle_reactivar),
                                onClick = onReactivar,
                                enabled = !state.sinConexion,
                            )
                        }
                        EstadoAlumno.BAJA -> { /* Ya manejado arriba */ }
                    }

                    Spacer(Modifier.height(GlassSpacing.xxl))
                    Text(
                        text = stringResource(R.string.alumnos_detalle_zona_baja),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(GlassSpacing.s))
                    Text(
                        text = stringResource(R.string.alumnos_detalle_aviso_baja, alumno.nombre),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(GlassSpacing.s))
                    GlassDestructiveButton(
                        text = stringResource(R.string.alumnos_detalle_boton_baja),
                        onClick = onAbrirDialogoBaja,
                        icon = R.drawable.ic_trash,
                        enabled = !state.sinConexion,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(GlassSpacing.xxl))
            }
        }
    }

    // Diálogo de confirmación de baja
    if (state.mostrarDialogoBaja && state.alumno != null) {
        GlassDialog(
            onDismiss = onCerrarDialogoBaja,
            titulo = stringResource(R.string.alumnos_detalle_dialogo_titulo, state.alumno.nombre),
            contenido = {
                Column {
                    Text(
                        text = stringResource(R.string.alumnos_detalle_dialogo_cuerpo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlasserTheme.colors.textSecondary,
                    )
                    Spacer(Modifier.height(GlassSpacing.l))
                    GlassSelectionChip(
                        text = stringResource(R.string.alumnos_detalle_dialogo_check),
                        selected = state.confirmaBaja,
                        onClick = { onConfirmaBajaChange(!state.confirmaBaja) },
                        multiple = true,
                    )
                }
            },
            acciones = {
                GlassTextButton(
                    text = stringResource(R.string.alumnos_detalle_dialogo_cancelar),
                    onClick = onCerrarDialogoBaja,
                )
                GlassDestructiveButton(
                    text = stringResource(R.string.alumnos_detalle_dialogo_confirmar),
                    onClick = onConfirmarBaja,
                    enabled = state.confirmaBaja && !state.realizandoBaja,
                    modifier = Modifier,
                )
            },
        )
    }
}

private fun Instant.formatearFecha(): String =
    atZone(ZoneId.systemDefault()).format(FORMATO_FECHA)

@Preview(name = "Detalle — activo", widthDp = 360, heightDp = 800)
@Composable
private fun DetalleActivoPreview() {
    GlasserTheme {
        DetalleAlumnoContent(
            state = DetalleAlumnoUiState(
                alumno = Alumno(
                    id = "1",
                    nombre = "Tomás Medina",
                    email = "tomas@mail.com",
                    estado = EstadoAlumno.ACTIVO,
                    restriccionesSalud = "Molestia de hombro derecho",
                    consentimientoEn = Instant.now(),
                    creadoEn = Instant.now(),
                ),
                cargando = false,
                restriccionesEditadas = "Molestia de hombro derecho",
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onAbrirRutina = {},
            onRestriccionesChange = {},
            onGuardar = {},
            onPausar = {},
            onReactivar = {},
            onAbrirDialogoBaja = {},
            onCerrarDialogoBaja = {},
            onConfirmaBajaChange = {},
            onConfirmarBaja = {},
        )
    }
}

@Preview(name = "Detalle — de baja", widthDp = 360, heightDp = 480)
@Composable
private fun DetalleBajaPreview() {
    GlasserTheme {
        DetalleAlumnoContent(
            state = DetalleAlumnoUiState(
                alumno = Alumno(
                    id = "1",
                    nombre = "Tomás Medina",
                    email = "tomas@mail.com",
                    estado = EstadoAlumno.BAJA,
                    restriccionesSalud = "Molestia de hombro derecho",
                    consentimientoEn = null,
                    creadoEn = Instant.now(),
                ),
                cargando = false,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onAbrirRutina = {},
            onRestriccionesChange = {},
            onGuardar = {},
            onPausar = {},
            onReactivar = {},
            onAbrirDialogoBaja = {},
            onCerrarDialogoBaja = {},
            onConfirmaBajaChange = {},
            onConfirmarBaja = {},
        )
    }
}
