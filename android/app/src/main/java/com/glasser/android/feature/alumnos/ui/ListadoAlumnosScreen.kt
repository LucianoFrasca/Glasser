package com.glasser.android.feature.alumnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassPill
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import java.time.Instant

@Composable
fun ListadoAlumnosScreen(
    onAltaClick: () -> Unit,
    onAlumnoClick: (String) -> Unit,
    barraInferior: @Composable () -> Unit,
    viewModel: ListadoAlumnosViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ListadoAlumnosContent(
        state = uiState,
        onAltaClick = onAltaClick,
        onAlumnoClick = onAlumnoClick,
        onBusquedaChange = viewModel::onBusquedaChange,
        onFiltroEstadoChange = viewModel::onFiltroEstadoChange,
        onReintentarSincro = viewModel::onReintentarSincro,
        barraInferior = barraInferior,
    )
}

@Composable
fun ListadoAlumnosContent(
    state: ListadoAlumnosUiState,
    onAltaClick: () -> Unit,
    onAlumnoClick: (String) -> Unit,
    onBusquedaChange: (String) -> Unit,
    onFiltroEstadoChange: (EstadoAlumno?) -> Unit,
    onReintentarSincro: () -> Unit,
    barraInferior: @Composable () -> Unit = {},
) {
    val colors = GlasserTheme.colors
    val agregarCd = stringResource(R.string.alumnos_listado_agregar_cd)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.alumnos_listado_titulo),
                action = {
                    GlassIconButton(
                        icon = R.drawable.ic_plus,
                        contentDescription = agregarCd,
                        onClick = onAltaClick,
                    )
                },
            )
        },
        bottomBar = barraInferior,
    ) {
        if (state.cargando && state.lista.isEmpty()) {
            Spacer(Modifier.height(GlassSpacing.xxxl))
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(40.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(GlassSpacing.l))
            Text(
                text = stringResource(R.string.alumnos_listado_cargando),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            return@GlassScreen
        }

        Spacer(Modifier.height(GlassSpacing.s))

        // Banner de error/sin conexión encima de la lista (no la oculta)
        if (state.errorSincro != null) {
            val mensaje = if (state.errorSincro is ErrorDeAlumno.SinConexion) {
                stringResource(R.string.alumnos_listado_sin_conexion)
            } else {
                stringResource(R.string.alumnos_listado_error)
            }
            GlassErrorBanner(message = mensaje, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(GlassSpacing.s))
        }

        GlassTextField(
            value = state.filtroBusqueda,
            onValueChange = onBusquedaChange,
            label = "",
            hint = stringResource(R.string.alumnos_listado_buscar_hint),
            leadingIcon = R.drawable.ic_search,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.s))

        // Chips de filtro
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.s),
        ) {
            GlassSelectionChip(
                text = stringResource(R.string.alumnos_listado_filtro_todos),
                selected = state.filtroEstado == null,
                onClick = { onFiltroEstadoChange(null) },
            )
            EstadoAlumno.entries.forEach { estado ->
                GlassSelectionChip(
                    text = estado.textoFiltro(),
                    selected = state.filtroEstado == estado,
                    onClick = { onFiltroEstadoChange(estado) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.l))

        when {
            state.lista.isEmpty() -> {
                // Estado vacío: sin alumnos aún
                Spacer(Modifier.height(GlassSpacing.xxl))
                Text(
                    text = stringResource(R.string.alumnos_listado_vacio_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = stringResource(R.string.alumnos_listado_vacio_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(GlassSpacing.l))
                GlassPrimaryButton(
                    text = stringResource(R.string.alumnos_listado_vacio_boton),
                    onClick = onAltaClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.sinResultadosDeBusqueda -> {
                Text(
                    text = stringResource(R.string.alumnos_listado_sin_resultados),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                    state.listaFiltrada.forEach { alumno ->
                        AlumnoItem(alumno = alumno, onClick = { onAlumnoClick(alumno.id) })
                    }
                }
            }
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

@Composable
private fun AlumnoItem(alumno: Alumno, onClick: () -> Unit) {
    val colors = GlasserTheme.colors
    val estadoTexto = alumno.estado.textoChip()
    val cardCd = "${alumno.nombre}, $estadoTexto"

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = cardCd
            },
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            AvatarIniciales(nombre = alumno.nombre)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alumno.nombre,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            GlassStatusChip(
                text = estadoTexto,
                tone = alumno.estado.tono(),
            )
        }
    }
}

/**
 * Avatar con iniciales: decorativo, sin interacción propia. Reutiliza los mismos tokens visuales
 * que un ícono circular pero no es un GlassIconButton (que requiere onClick y anularía el ripple
 * de la tarjeta).
 */
@Composable
internal fun AvatarIniciales(nombre: String) {
    val colors = GlasserTheme.colors
    val iniciales = nombre
        .trim()
        .split(" ")
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }

    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color = colors.controlFill, shape = GlassPill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = iniciales,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun EstadoAlumno.textoFiltro(): String = when (this) {
    EstadoAlumno.ACTIVO -> stringResource(R.string.alumnos_listado_filtro_activos)
    EstadoAlumno.INVITADO -> stringResource(R.string.alumnos_listado_filtro_invitados)
    EstadoAlumno.PAUSADO -> stringResource(R.string.alumnos_listado_filtro_pausados)
    EstadoAlumno.BAJA -> stringResource(R.string.alumnos_listado_filtro_baja)
}

@Composable
internal fun EstadoAlumno.textoChip(): String = when (this) {
    EstadoAlumno.INVITADO -> stringResource(R.string.alumnos_estado_invitado)
    EstadoAlumno.ACTIVO -> stringResource(R.string.alumnos_estado_activo)
    EstadoAlumno.PAUSADO -> stringResource(R.string.alumnos_estado_pausado)
    EstadoAlumno.BAJA -> stringResource(R.string.alumnos_estado_baja)
}

internal fun EstadoAlumno.tono(): GlassStatusTone = when (this) {
    EstadoAlumno.INVITADO -> GlassStatusTone.Info
    EstadoAlumno.ACTIVO -> GlassStatusTone.Positive
    EstadoAlumno.PAUSADO -> GlassStatusTone.Neutral
    EstadoAlumno.BAJA -> GlassStatusTone.Neutral
}

@Preview(name = "Listado — cargando", widthDp = 360, heightDp = 640)
@Composable
private fun ListadoCargandoPreview() {
    GlasserTheme {
        ListadoAlumnosContent(
            state = ListadoAlumnosUiState(cargando = true),
            onAltaClick = {},
            onAlumnoClick = {},
            onBusquedaChange = {},
            onFiltroEstadoChange = {},
            onReintentarSincro = {},
        )
    }
}

@Preview(name = "Listado — vacío", widthDp = 360, heightDp = 640)
@Composable
private fun ListadoVacioPreview() {
    GlasserTheme {
        ListadoAlumnosContent(
            state = ListadoAlumnosUiState(cargando = false),
            onAltaClick = {},
            onAlumnoClick = {},
            onBusquedaChange = {},
            onFiltroEstadoChange = {},
            onReintentarSincro = {},
        )
    }
}

@Preview(name = "Listado — con alumnos", widthDp = 360, heightDp = 640)
@Composable
private fun ListadoConAlumnosPreview() {
    GlasserTheme {
        val alumnos = listOf(
            Alumno("1", "Tomás Medina", "tomas@mail.com", EstadoAlumno.ACTIVO, null, null, Instant.now()),
            Alumno("2", "Julia Pérez", "julia@mail.com", EstadoAlumno.INVITADO, null, null, Instant.now()),
            Alumno("3", "Rodrigo Luna", "rodrigo@mail.com", EstadoAlumno.PAUSADO, null, null, Instant.now()),
        )
        ListadoAlumnosContent(
            state = ListadoAlumnosUiState(lista = alumnos, cargando = false),
            onAltaClick = {},
            onAlumnoClick = {},
            onBusquedaChange = {},
            onFiltroEstadoChange = {},
            onReintentarSincro = {},
        )
    }
}
