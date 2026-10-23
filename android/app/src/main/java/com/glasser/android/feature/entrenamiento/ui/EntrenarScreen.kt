package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Pantalla Entrenar: los días de la rutina vigente con todos sus ejercicios, sin gestos para
 * abrirlos. Todavía no tiene botón para empezar un día: la sesión llega en la parte 10b.
 * [onIrAHoy] cambia de pestaña.
 */
@Composable
fun EntrenarScreen(
    onIrAHoy: () -> Unit,
    viewModel: InicioAlumnoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    AvisoPorSnackbar(
        eventos = viewModel.sinConexionAlRevisar,
        mensaje = stringResource(R.string.entrenamiento_snackbar_sin_conexion),
        snackbarHostState = snackbarHostState,
    )

    EntrenarContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAHoy = onIrAHoy,
        onReintentar = viewModel::onReintentar,
    )
}

@Composable
fun EntrenarContent(
    state: InicioAlumnoUiState,
    snackbarHostState: SnackbarHostState,
    onIrAHoy: () -> Unit,
    onReintentar: () -> Unit,
) {
    GlassScreen(
        topBar = { GlassTopBar(title = stringResource(R.string.entrenamiento_entrenar_titulo)) },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.ENTRENAR,
                    onIrAHoy = onIrAHoy,
                    onIrAEntrenar = {},
                )
            }
        },
        scrollable = false,
    ) {
        when (val rutina = state.rutina) {
            is EstadoRutinaAlumno.ConRutina -> {
                val dias = rutina.rutina.dias
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = GlassSpacing.s, bottom = GlassSpacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
                ) {
                    item {
                        Text(
                            text = pluralStringResource(
                                R.plurals.entrenamiento_entrenar_subtitulo,
                                dias.size,
                                dias.size,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlasserTheme.colors.textPrimary,
                        )
                    }
                    itemsIndexed(dias, key = { _, dia -> dia.id }) { indice, dia ->
                        TarjetaDeDia(
                            dia = dia,
                            posicion = indice + 1,
                            sugerido = indice == rutina.posicionDiaSugerido,
                        )
                    }
                }
            }
            else -> EstadoSinRutina(estado = rutina, revisando = state.revisando, onReintentar = onReintentar)
        }
    }
}

/**
 * Un día con todos sus ejercicios. No es clickeable: empezar va a ser un botón explícito (10b), para
 * que tocar la lista nunca cree una sesión sin querer. El nombre y el chip "Te toca" se apilan con
 * fuente grande.
 */
@Composable
private fun TarjetaDeDia(dia: DiaDeRutina, posicion: Int, sugerido: Boolean) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val cantidad = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, dia.ejercicios.size, dia.ejercicios.size)
    val descripcion = buildString {
        append(resources.diaHablado(posicion, dia.nombre))
        if (sugerido) append(resources.getString(R.string.entrenamiento_entrenar_te_toca_hablado))
        append(". ")
        append(cantidad)
        dia.ejercicios.forEach { ejercicio ->
            append(". ")
            append(resources.ejercicioHablado(ejercicio))
        }
        append('.')
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
            verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = etiquetaDia(posicion, dia.nombre),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            if (sugerido) {
                GlassStatusChip(
                    text = stringResource(R.string.entrenamiento_te_toca),
                    tone = GlassStatusTone.Positive,
                )
            }
        }
        Text(
            text = cantidad,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            dia.ejercicios.forEach { ejercicio ->
                Column {
                    Text(
                        text = ejercicio.nombre,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = resources.parametrosDeEjercicio(ejercicio),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Preview(name = "Entrenar — con rutina", widthDp = 360, heightDp = 640)
@Composable
private fun EntrenarConRutinaPreview() {
    GlasserTheme {
        EntrenarContent(
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAHoy = {},
            onReintentar = {},
        )
    }
}

@Preview(name = "Entrenar — error al descargar", widthDp = 360, heightDp = 640)
@Composable
private fun EntrenarErrorPreview() {
    GlasserTheme {
        EntrenarContent(
            state = InicioAlumnoUiState(rutina = EstadoRutinaAlumno.ErrorDeDescarga),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAHoy = {},
            onReintentar = {},
        )
    }
}
