package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import java.time.Instant
import java.time.LocalDate

/** Desde esta escala de fuente los botones de semana se apilan. */
private const val ESCALA_PARA_APILAR_BOTONES = 1.15f

/** Con menos ancho que este (320 dp menos márgenes) los botones de semana se apilan. */
private val ANCHO_PARA_APILAR_BOTONES = 300.dp

/** "Tu semana": el resumen semanal del alumno. Oculta la barra inferior; atrás vuelve a Hoy. */
@Composable
fun TuSemanaScreen(onVolver: () -> Unit, onRevisarConsentimiento: () -> Unit, viewModel: TuSemanaViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TuSemanaContent(
        state = state,
        onVolver = onVolver,
        onRevisarConsentimiento = onRevisarConsentimiento,
        onSemanaAnterior = viewModel::onSemanaAnterior,
        onSemanaSiguiente = viewModel::onSemanaSiguiente,
        onReintentar = viewModel::onReintentar,
        ahora = Instant.now(),
    )
}

@Composable
fun TuSemanaContent(
    state: TuSemanaUiState,
    onVolver: () -> Unit,
    onRevisarConsentimiento: () -> Unit,
    onSemanaAnterior: () -> Unit,
    onSemanaSiguiente: () -> Unit,
    onReintentar: () -> Unit,
    ahora: Instant,
) {
    val haptico = LocalHapticFeedback.current
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val anterior = { haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSemanaAnterior() }
    val siguiente = { haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSemanaSiguiente() }
    val navegacion: @Composable () -> Unit = {
        NavegacionDeSemanas(state = state, onAnterior = anterior, onSiguiente = siguiente)
    }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.engagement_semana_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.engagement_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = {
            // Con fuente grande los botones scrollean con el contenido para no comerse la pantalla (engagement.md 9).
            if (state.mostrarNavegacion && !fuenteGrande) {
                Box(
                    modifier = Modifier
                        .widthIn(max = GlassSpacing.MaxContentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.m),
                ) { navegacion() }
            }
        },
    ) {
        if (state.mostrarNavegacion) {
            CabeceraDeSemana(state)
            Spacer(Modifier.height(GlassSpacing.m))
        }
        CuerpoDeSemana(
            state = state,
            onReintentar = onReintentar,
            onVolverALaSiguiente = siguiente,
            onRevisarConsentimiento = onRevisarConsentimiento,
            ahora = ahora,
        )
        if (state.mostrarNavegacion && fuenteGrande) {
            Spacer(Modifier.height(GlassSpacing.l))
            navegacion()
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

@Composable
private fun CabeceraDeSemana(state: TuSemanaUiState) {
    val colors = GlasserTheme.colors
    val fin = state.semana.plusDays(6)
    val rango = stringResource(R.string.engagement_semana_rango, diaYMes(state.semana), diaYMes(fin))
    val atras = semanasAtras(state.ultimaCerrada, state.semana).toInt()
    val relativo = if (atras <= 1) {
        stringResource(R.string.engagement_semana_pasada)
    } else {
        pluralStringResource(R.plurals.engagement_semana_hace, atras, atras)
    }
    val descripcion = stringResource(
        R.string.engagement_semana_rango_cd,
        diaYMesLargo(state.semana),
        diaYMesLargo(fin),
        relativo,
    )
    Column(modifier = Modifier.semantics(mergeDescendants = true) { heading(); contentDescription = descripcion }) {
        Text(text = rango, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(text = relativo, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

@Composable
private fun CuerpoDeSemana(
    state: TuSemanaUiState,
    onReintentar: () -> Unit,
    onVolverALaSiguiente: () -> Unit,
    onRevisarConsentimiento: () -> Unit,
    ahora: Instant,
) {
    when (val contenido = state.contenido) {
        ContenidoDeSemana.Cargando -> EsqueletoDeSemana()
        is ContenidoDeSemana.Resumen -> {
            val aviso = contenido.aviso
            WeekSummaryContent(
                resumen = contenido.resumen,
                hayRegistrosSinEnviar = state.hayRegistrosSinEnviar && state.esLaUltimaCerrada,
            )
            if (aviso == AvisoDeResumen.SinConexion) {
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = textoDeAntiguedad(
                        antiguedadDe(java.time.Duration.between(contenido.resumen.actualizadoEn, ahora)),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlasserTheme.colors.textSecondary,
                )
            }
            if (aviso == AvisoDeResumen.ConError) {
                Spacer(Modifier.height(GlassSpacing.m))
                GlassErrorBanner(message = stringResource(R.string.engagement_semana_error))
                GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
            }
        }
        ContenidoDeSemana.SinResumenTodavia -> MensajeCentrado(
            titulo = stringResource(R.string.engagement_semana_vacio_titulo),
            cuerpo = stringResource(R.string.engagement_semana_vacio_cuerpo),
            conIcono = true,
        )
        ContenidoDeSemana.SinResumenDeEsaSemana -> MensajeCentrado(
            titulo = stringResource(R.string.engagement_semana_vacia_esa_semana),
            accion = stringResource(R.string.engagement_semana_volver_a_siguiente),
            onAccion = onVolverALaSiguiente,
        )
        ContenidoDeSemana.SinConsentimiento -> MensajeCentrado(
            titulo = stringResource(R.string.engagement_semana_sin_consentimiento),
            accion = stringResource(R.string.engagement_semana_revisar_consentimiento),
            onAccion = onRevisarConsentimiento,
        )
        ContenidoDeSemana.SinConexion -> MensajeCentrado(
            titulo = stringResource(R.string.engagement_semana_sin_conexion),
            accion = stringResource(R.string.engagement_reintentar),
            onAccion = onReintentar,
        )
        ContenidoDeSemana.Error -> {
            GlassErrorBanner(message = stringResource(R.string.engagement_semana_error))
            GlassTextButton(text = stringResource(R.string.engagement_reintentar), onClick = onReintentar)
        }
    }
}

@Composable
private fun MensajeCentrado(
    titulo: String,
    cuerpo: String? = null,
    conIcono: Boolean = false,
    accion: String? = null,
    onAccion: () -> Unit = {},
) {
    val colors = GlasserTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GlassSpacing.xxl)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (conIcono) {
            // Decorativo: el título ya dice qué pasa.
            GlassIcon(icon = R.drawable.ic_calendar, tint = colors.textSecondary, size = 40.dp)
            Spacer(Modifier.height(GlassSpacing.m))
        }
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (cuerpo != null) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = cuerpo,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (accion != null) {
            Spacer(Modifier.height(GlassSpacing.m))
            GlassTextButton(text = accion, onClick = onAccion)
        }
    }
}

/** Tres tarjetas sin alturas de texto fijas, mientras responde la red con Room vacío (tope de 10 s). */
@Composable
private fun EsqueletoDeSemana() {
    val descripcion = stringResource(R.string.engagement_semana_cargando)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = descripcion
                stateDescription = descripcion
                liveRegion = LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(GlasserTheme.colors.glassNormal, MaterialTheme.shapes.large),
            )
        }
    }
}

/** "Semana anterior" y "Semana siguiente": dos botones de 48 dp, apilados con fuente grande, y el motivo de cada límite. */
@Composable
private fun NavegacionDeSemanas(
    state: TuSemanaUiState,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val fuente = LocalDensity.current.fontScale
    val motivoAnterior = stringResource(R.string.engagement_semana_limite_anterior)
    val motivoSiguiente = stringResource(R.string.engagement_semana_limite_siguiente)
    val destinoAnterior = state.semana.minusWeeks(1)
    val destinoSiguiente = state.semana.plusWeeks(1)
    val anterior: @Composable (Modifier) -> Unit = { modifier ->
        BotonDeSemana(
            texto = stringResource(R.string.engagement_semana_anterior),
            destino = destinoAnterior,
            habilitado = state.puedeIrALaAnterior,
            onClick = onAnterior,
            modifier = modifier,
        )
    }
    val siguiente: @Composable (Modifier) -> Unit = { modifier ->
        BotonDeSemana(
            texto = stringResource(R.string.engagement_semana_siguiente),
            destino = destinoSiguiente,
            habilitado = state.puedeIrALaSiguiente,
            onClick = onSiguiente,
            modifier = modifier,
        )
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Lado a lado solo si entran sin cortar el texto: con 320 dp y fuente algo más grande ya no entran (rev. UX).
        val apilados = fuente >= ESCALA_PARA_APILAR_BOTONES || maxWidth < ANCHO_PARA_APILAR_BOTONES
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            if (apilados) {
                anterior(Modifier.fillMaxWidth())
                siguiente(Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s), modifier = Modifier.fillMaxWidth()) {
                    anterior(Modifier.weight(1f))
                    siguiente(Modifier.weight(1f))
                }
            }
            // Un botón deshabilitado dice por qué, con texto y no solo con el estado.
            if (!state.puedeIrALaAnterior) {
                Text(text = motivoAnterior, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            if (!state.puedeIrALaSiguiente) {
                Text(text = motivoSiguiente, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun BotonDeSemana(
    texto: String,
    destino: LocalDate,
    habilitado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val descripcion = stringResource(
        R.string.engagement_semana_ir_a_cd,
        texto,
        diaYMesLargo(destino),
        diaYMesLargo(destino.plusDays(6)),
    )
    GlassCompactButton(
        text = texto,
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier.semantics {
            contentDescription = descripcion
        },
    )
}

private val RESUMEN_DE_EJEMPLO = ResumenSemanal(
    alumnoId = "a-1",
    semanaInicio = LocalDate.of(2026, 10, 26),
    semanaFin = LocalDate.of(2026, 11, 1),
    entrenamientos = 4,
    series = 18,
    volumenCentesimasKg = 1_245_000,
    comidasRegistradas = 17,
    comidasAsignadas = 21,
    adherenciaCentesimas = 81,
    rachaAlCierre = 5,
    variacionPesoCentesimasKg = -80,
    calculadoEn = Instant.parse("2026-11-02T11:14:00Z"),
    actualizadoEn = Instant.parse("2026-11-02T11:15:00Z"),
)

@Preview(name = "Tu semana", widthDp = 360, heightDp = 720)
@Composable
private fun TuSemanaPreview() {
    GlasserTheme {
        TuSemanaContent(
            state = TuSemanaUiState(
                semana = LocalDate.of(2026, 10, 26),
                ultimaCerrada = LocalDate.of(2026, 10, 26),
                contenido = ContenidoDeSemana.Resumen(RESUMEN_DE_EJEMPLO),
            ),
            onVolver = {},
            onRevisarConsentimiento = {},
            onSemanaAnterior = {},
            onSemanaSiguiente = {},
            onReintentar = {},
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
        )
    }
}

@Preview(name = "Tu semana — 200 % a 320 dp", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun TuSemanaFuenteGrandePreview() {
    GlasserTheme {
        TuSemanaContent(
            state = TuSemanaUiState(
                semana = LocalDate.of(2026, 10, 19),
                ultimaCerrada = LocalDate.of(2026, 10, 26),
                contenido = ContenidoDeSemana.Resumen(RESUMEN_DE_EJEMPLO, AvisoDeResumen.SinConexion),
            ),
            onVolver = {},
            onRevisarConsentimiento = {},
            onSemanaAnterior = {},
            onSemanaSiguiente = {},
            onReintentar = {},
            ahora = Instant.parse("2026-11-03T12:00:00Z"),
        )
    }
}
