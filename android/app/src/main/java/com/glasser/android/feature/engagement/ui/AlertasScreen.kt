package com.glasser.android.feature.engagement.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Las alertas de un alumno del coach, desde el detalle del alumno. Atrás vuelve al detalle. */
@Composable
fun AlertasScreen(onVolver: () -> Unit, hayAlumno: Boolean, viewModel: AlertasViewModel) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    // Sin alumno seleccionado (por ejemplo tras la muerte del proceso) no hay nada que cargar: se sale por "Volver".
    val state = if (hayAlumno) estado else AlertasUiState(pantalla = PantallaDeAlertas.NoEncontrado)
    val snackbarHostState = remember { SnackbarHostState() }
    val haptico = LocalHapticFeedback.current
    val mensajeMarcada = stringResource(R.string.engagement_alertas_marcada)
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                AlertasEvento.AlertaMarcada -> {
                    haptico.performHapticFeedback(HapticFeedbackType.Confirm)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(mensajeMarcada)
                }
                AlertasEvento.NoSePudoMarcar -> haptico.performHapticFeedback(HapticFeedbackType.Reject)
            }
        }
    }
    AlertasContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onMarcarVista = viewModel::onMarcarVista,
        onReintentar = viewModel::onReintentar,
    )
}

@Composable
fun AlertasContent(
    state: AlertasUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onMarcarVista: (String) -> Unit,
    onReintentar: () -> Unit,
) {
    val nombre = state.nombre ?: stringResource(R.string.engagement_coach_este_alumno)
    // Con fuente grande el título de la barra no alcanza para un nombre largo (se cortaría a 2 líneas): el nombre baja al contenido.
    val nombreAparte = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE && state.nombre != null
    val titulo = state.nombre?.takeIf { !nombreAparte }?.let { stringResource(R.string.engagement_alertas_titulo_con_nombre, it) }
        ?: stringResource(R.string.engagement_alertas_titulo)
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = titulo,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.engagement_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = { SnackbarHost(hostState = snackbarHostState) },
    ) {
        if (nombreAparte) {
            Text(
                text = state.nombre.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = GlasserTheme.colors.textPrimary,
                modifier = Modifier.padding(bottom = GlassSpacing.s),
            )
        }
        when (state.aviso) {
            AvisoDeAlertas.SinConexion -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_alertas_sin_conexion_con_copia))
                // El motivo de los botones deshabilitados se dice una sola vez, acá, y no en cada tarjeta.
                if ((state.pantalla as? PantallaDeAlertas.Lista)?.abiertas?.isNotEmpty() == true) {
                    Text(
                        text = stringResource(R.string.engagement_alertas_marcar_necesita_conexion),
                        style = MaterialTheme.typography.bodySmall,
                        color = GlasserTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = GlassSpacing.xs),
                    )
                }
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
            AvisoDeAlertas.ConError -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_alertas_error))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
            AvisoDeAlertas.Ninguno -> Unit
        }
        when (val pantalla = state.pantalla) {
            PantallaDeAlertas.Cargando ->
                EsqueletoDeTarjetas(cantidad = 3, descripcion = stringResource(R.string.engagement_alertas_cargando))
            is PantallaDeAlertas.Lista -> ListaDeAlertas(pantalla, state, nombre, onMarcarVista)
            PantallaDeAlertas.SinConexion -> MensajeCentrado(
                titulo = stringResource(R.string.engagement_alertas_sin_conexion_sin_copia),
                accion = stringResource(R.string.engagement_reintentar),
                onAccion = onReintentar,
            )
            PantallaDeAlertas.Error -> {
                GlassErrorBanner(message = stringResource(R.string.engagement_alertas_error))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
            PantallaDeAlertas.NoEncontrado -> MensajeCentrado(
                titulo = stringResource(R.string.engagement_coach_no_encontrado),
                accion = stringResource(R.string.engagement_coach_volver),
                onAccion = onVolver,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

@Composable
private fun ListaDeAlertas(
    pantalla: PantallaDeAlertas.Lista,
    state: AlertasUiState,
    nombre: String,
    onMarcarVista: (String) -> Unit,
) {
    val colors = GlasserTheme.colors
    if (pantalla.abiertas.isEmpty() && pantalla.vistas.isEmpty()) {
        MensajeCentrado(
            titulo = stringResource(R.string.engagement_alertas_vacio_titulo, nombre),
            cuerpo = stringResource(R.string.engagement_alertas_vacio_cuerpo),
        )
        return
    }
    if (pantalla.abiertas.isEmpty()) {
        Text(
            text = stringResource(R.string.engagement_alertas_solo_vistas, nombre),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    } else {
        EncabezadoDeSeccion(stringResource(R.string.engagement_alertas_abiertas, pantalla.abiertas.size))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            pantalla.abiertas.forEach { tarjeta ->
                TarjetaDeAlertaAbierta(
                    tarjeta = tarjeta,
                    nombre = nombre,
                    marcando = tarjeta.id in state.marcando,
                    puedeMarcar = state.puedeMarcar,
                    error = state.errores[tarjeta.id],
                    onMarcarVista = { onMarcarVista(tarjeta.id) },
                )
            }
        }
    }
    if (pantalla.vistas.isNotEmpty()) {
        EncabezadoDeSeccion(stringResource(R.string.engagement_alertas_vistas, pantalla.vistas.size))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            pantalla.vistas.forEach { tarjeta -> TarjetaDeAlertaVista(tarjeta) }
        }
    }
}

@Composable
private fun EncabezadoDeSeccion(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier
            .padding(top = GlassSpacing.l, bottom = GlassSpacing.s)
            .semantics { heading() },
    )
}

/**
 * Una alerta abierta. El texto se lee como un solo foco y el botón va aparte, al borde inferior de la tarjeta. Sin red
 * el botón se deshabilita y la tarjeta dice por qué (6.4).
 */
@Composable
private fun TarjetaDeAlertaAbierta(
    tarjeta: TarjetaDeAlerta,
    nombre: String,
    marcando: Boolean,
    puedeMarcar: Boolean,
    error: ErrorAlMarcar?,
    onMarcarVista: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val alerta = tarjeta.principal
    val tipo = textoDelTipo(alerta.tipo)
    val mensaje = mensajeDeAlerta(alerta)
    val extra = tarjeta.racha?.let { mensajeDeAlerta(it) }
    val fechas = fechasDeAlerta(alerta)
    val descripcion = listOfNotNull("$tipo: $mensaje", extra, fechas).joinToString(" ")
    val descripcionDelBoton = stringResource(R.string.engagement_alertas_marcar_vista_cd, tipo, nombre)
    val noDisponible = stringResource(R.string.engagement_alertas_marcar_no_disponible)
    val textoMarcando = stringResource(R.string.engagement_alertas_marcando)

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
        ) {
            // Violeta Info con ícono y texto: un aviso para mirar, no una falta ni un error (engagement.md 0.1).
            // Cada tipo lleva su propio ícono: "sin actividad" (nada registrado) y "sin entrenar" (no hay
            // entrenamientos, aunque pueda haber otros registros) no son lo mismo. El color no distingue solo.
            GlassStatusChip(text = tipo, tone = GlassStatusTone.Info, icon = iconoDelTipo(alerta.tipo))
            Spacer(Modifier.height(GlassSpacing.s))
            Text(text = mensaje, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            if (extra != null) {
                Spacer(Modifier.height(GlassSpacing.xs))
                Text(text = extra, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Spacer(Modifier.height(GlassSpacing.xs))
            Text(text = fechas, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (error != null) {
            Spacer(Modifier.height(GlassSpacing.s))
            GlassErrorBanner(
                message = stringResource(
                    if (error == ErrorAlMarcar.YaNoDisponible) {
                        R.string.engagement_alertas_ya_no_disponible
                    } else {
                        R.string.engagement_alertas_error_marcar
                    },
                ),
                compact = true,
            )
        }
        Spacer(Modifier.height(GlassSpacing.m))
        GlassCompactButton(
            text = stringResource(if (marcando) R.string.engagement_alertas_marcando else R.string.engagement_alertas_marcar_vista),
            onClick = onMarcarVista,
            enabled = puedeMarcar && !marcando,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = descripcionDelBoton
                    // El contentDescription tapa el texto visible: el estado en curso se dice por stateDescription.
                    if (marcando) stateDescription = textoMarcando else if (!puedeMarcar) stateDescription = noDisponible
                },
        )
    }
}

/** Una alerta ya vista: tarjeta `Pending`, sin botón, con "Vista el…". */
@Composable
private fun TarjetaDeAlertaVista(tarjeta: TarjetaDeAlerta) {
    val colors = GlasserTheme.colors
    val alerta = tarjeta.principal
    val texto = stringResource(
        R.string.engagement_alertas_vista_resumen,
        textoDelTipo(alerta.tipo),
        diaYMes(diaDe(alerta.vistaEn ?: alerta.creadaEn)),
    )
    GlassCard(variant = GlassCardVariant.Pending, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Decorativa: el texto ya dice que está vista.
            GlassIcon(icon = R.drawable.ic_check, tint = colors.textSecondary, size = 20.dp)
            Spacer(Modifier.width(GlassSpacing.s))
            Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
    }
}

/** Ícono del chip de cada tipo. Decorativo: el texto del chip ya dice el tipo. */
@DrawableRes
internal fun iconoDelTipo(tipo: TipoDeAlerta): Int = when (tipo) {
    TipoDeAlerta.INACTIVIDAD -> R.drawable.ic_alert
    TipoDeAlerta.SIN_ENTRENAR -> R.drawable.ic_dumbbell
    TipoDeAlerta.RACHA_PERDIDA -> R.drawable.ic_flame
}

@Composable
private fun textoDelTipo(tipo: TipoDeAlerta): String = when (tipo) {
    TipoDeAlerta.INACTIVIDAD -> stringResource(R.string.engagement_tablero_chip_sin_actividad)
    TipoDeAlerta.SIN_ENTRENAR -> stringResource(R.string.engagement_alertas_tipo_sin_entrenar)
    TipoDeAlerta.RACHA_PERDIDA -> stringResource(R.string.engagement_alertas_tipo_racha)
}

/** El hecho en lenguaje neutro para el coach: nada de "abandonó" ni "faltó" (engagement.md 0.1). */
@Composable
private fun mensajeDeAlerta(alerta: Alerta): String {
    val valor = alerta.valor
    return when (alerta.tipo) {
        TipoDeAlerta.INACTIVIDAD -> when {
            valor == null -> stringResource(R.string.engagement_alertas_inactividad_sin_dato)
            valor == 1 -> stringResource(R.string.engagement_alertas_inactividad_ayer)
            else -> pluralStringResource(R.plurals.engagement_alertas_inactividad, valor, valor)
        }
        TipoDeAlerta.SIN_ENTRENAR -> stringResource(R.string.engagement_alertas_sin_entrenar)
        TipoDeAlerta.RACHA_PERDIDA ->
            if (valor == null) {
                stringResource(R.string.engagement_alertas_racha_sin_dato)
            } else {
                pluralStringResource(R.plurals.engagement_alertas_racha, valor, valor)
            }
    }
}

@Composable
private fun fechasDeAlerta(alerta: Alerta): String = stringResource(
    R.string.engagement_alertas_fechas,
    stringResource(R.string.engagement_alertas_semana_del, diaYMes(alerta.semanaInicio)),
    stringResource(R.string.engagement_alertas_aviso_del, diaYMes(diaDe(alerta.creadaEn))),
)

private fun diaDe(instante: Instant): LocalDate = instante.atZone(ZoneId.systemDefault()).toLocalDate()

private val ALERTA_DE_EJEMPLO = Alerta(
    id = "al-1",
    alumnoId = "a-1",
    tipo = TipoDeAlerta.INACTIVIDAD,
    estado = EstadoDeAlerta.ABIERTA,
    semanaInicio = LocalDate.of(2026, 11, 2),
    creadaEn = Instant.parse("2026-11-03T12:00:00Z"),
    vistaEn = null,
    valor = 5,
)

@Preview(name = "Alertas", widthDp = 360, heightDp = 720)
@Composable
private fun AlertasPreview() {
    GlasserTheme {
        AlertasContent(
            state = AlertasUiState(
                nombre = "Julia Pérez",
                pantalla = PantallaDeAlertas.Lista(
                    abiertas = listOf(TarjetaDeAlerta(ALERTA_DE_EJEMPLO)),
                    vistas = listOf(
                        TarjetaDeAlerta(
                            ALERTA_DE_EJEMPLO.copy(
                                id = "al-2",
                                tipo = TipoDeAlerta.SIN_ENTRENAR,
                                estado = EstadoDeAlerta.VISTA,
                                vistaEn = Instant.parse("2026-10-28T12:00:00Z"),
                            ),
                        ),
                    ),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onMarcarVista = {},
            onReintentar = {},
        )
    }
}

@Preview(name = "Alertas — sin conexión, 200 % a 320 dp", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun AlertasSinConexionPreview() {
    GlasserTheme {
        AlertasContent(
            state = AlertasUiState(
                nombre = "Julia Pérez",
                pantalla = PantallaDeAlertas.Lista(listOf(TarjetaDeAlerta(ALERTA_DE_EJEMPLO)), emptyList()),
                aviso = AvisoDeAlertas.SinConexion,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onMarcarVista = {},
            onReintentar = {},
        )
    }
}

@Preview(name = "Alertas — nombre largo, 200 % a 320 dp", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun AlertasNombreLargoPreview() {
    GlasserTheme {
        AlertasContent(
            state = AlertasUiState(
                nombre = "María Emilia Fernández de la Vega",
                pantalla = PantallaDeAlertas.Lista(listOf(TarjetaDeAlerta(ALERTA_DE_EJEMPLO)), emptyList()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {},
            onMarcarVista = {},
            onReintentar = {},
        )
    }
}
