package com.glasser.android.feature.rutinas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import androidx.compose.ui.text.input.ImeAction

/**
 * Pantalla B del constructor: los ejercicios de un día. [onVolver] sale hacia la lista de días;
 * [onAgregarEjercicio] abre el selector del catálogo y [onEditarEjercicio] el formulario de
 * parámetros del ejercicio que el ViewModel dejó en edición.
 */
@Composable
fun DiaRutinaScreen(
    onVolver: () -> Unit,
    onAgregarEjercicio: () -> Unit,
    onEditarEjercicio: () -> Unit,
    viewModel: ConstructorRutinaViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = rememberResources()
    val avisarMovimiento = rememberAvisoDeMovimiento(LocalHapticFeedback.current)

    // Sin día abierto (por ejemplo, al restaurar la pantalla sin borrador) no hay nada que mostrar.
    LaunchedEffect(state.dia == null) { if (state.dia == null) onVolver() }

    AvisosDeBaja(viewModel.eventos, snackbarHostState, viewModel::deshacerQuitar)

    val salir = {
        viewModel.cerrarDia()
        onVolver()
    }
    BackHandler(onBack = salir)

    DiaRutinaContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = salir,
        onNombreChange = viewModel::onNombreDiaChange,
        onAgregarEjercicio = onAgregarEjercicio,
        onEditarEjercicio = { indice ->
            viewModel.editarEjercicio(indice)
            onEditarEjercicio()
        },
        onMoverEjercicio = { indice, delta ->
            val ejercicio = state.dia?.ejercicios?.getOrNull(indice)
            if (ejercicio != null && viewModel.moverEjercicio(indice, delta)) {
                avisarMovimiento(
                    resources.getString(
                        R.string.rutinas_movido_anuncio,
                        ejercicio.ejercicio.nombre,
                        indice + delta + 1,
                        state.dia?.ejercicios?.size ?: 0,
                    ),
                )
            }
        },
        onQuitarEjercicio = viewModel::quitarEjercicio,
    )
}

@Composable
fun DiaRutinaContent(
    state: ConstructorRutinaUiState,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onNombreChange: (String) -> Unit,
    onAgregarEjercicio: () -> Unit,
    onEditarEjercicio: (Int) -> Unit,
    onMoverEjercicio: (indice: Int, delta: Int) -> Unit,
    onQuitarEjercicio: (Int) -> Unit,
) {
    val colors = GlasserTheme.colors
    val dia = state.dia ?: return
    val posicion = (state.diaActual ?: 0) + 1
    val ejercicios = dia.ejercicios

    val errorNombre = when {
        state.nombreDiaDemasiadoLargo -> stringResource(R.string.rutinas_dia_nombre_error_largo)
        state.nombreDiaRepetido -> stringResource(R.string.rutinas_dia_nombre_error_repetido)
        else -> null
    }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.rutinas_dia_etiqueta, posicion),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.rutinas_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = { SnackbarHost(hostState = snackbarHostState) },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        GlassTextField(
            value = state.nombreDiaTexto,
            onValueChange = onNombreChange,
            label = stringResource(R.string.rutinas_dia_nombre_label),
            hint = stringResource(R.string.rutinas_dia_nombre_hint),
            errorMessage = errorNombre,
            imeAction = ImeAction.Done,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))

        if (ejercicios.isEmpty()) {
            DiaSinEjercicios(nombreAlumno = state.nombreAlumno)
        } else {
            Text(
                text = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, ejercicios.size, ejercicios.size),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.m))
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                ejercicios.forEachIndexed { indice, ejercicio ->
                    EjercicioCard(
                        posicion = indice + 1,
                        ejercicio = ejercicio,
                        puedeSubir = indice > 0,
                        puedeBajar = indice < ejercicios.lastIndex,
                        onAbrir = { onEditarEjercicio(indice) },
                        onSubir = { onMoverEjercicio(indice, -1) },
                        onBajar = { onMoverEjercicio(indice, 1) },
                        onQuitar = { onQuitarEjercicio(indice) },
                    )
                }
            }
        }

        Spacer(Modifier.height(GlassSpacing.l))
        GlassPrimaryButton(
            text = stringResource(R.string.rutinas_ejercicio_agregar),
            onClick = onAgregarEjercicio,
            enabled = state.puedeAgregarEjercicio,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.puedeAgregarEjercicio) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.rutinas_ejercicios_tope),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }
}

@Composable
private fun DiaSinEjercicios(nombreAlumno: String?) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.l))
    Text(
        text = stringResource(R.string.rutinas_dia_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = if (nombreAlumno != null) {
            stringResource(R.string.rutinas_dia_vacio_cuerpo, nombreAlumno)
        } else {
            stringResource(R.string.rutinas_dia_vacio_cuerpo_sin_nombre)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun EjercicioCard(
    posicion: Int,
    ejercicio: BorradorEjercicio,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onAbrir: () -> Unit,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val nombre = ejercicio.ejercicio.nombre
    val carga = ejercicio.cargaSugeridaKg?.let(::formatearKg)
    val resumen = if (carga == null) {
        stringResource(
            R.string.rutinas_ejercicio_resumen,
            ejercicio.series,
            ejercicio.repeticionesMin,
            resources.descansoCorto(ejercicio.descansoSegundos),
        )
    } else {
        stringResource(
            R.string.rutinas_ejercicio_resumen_carga,
            ejercicio.series,
            ejercicio.repeticionesMin,
            resources.descansoCorto(ejercicio.descansoSegundos),
            carga,
        )
    }
    val seriesHablado = pluralStringResource(R.plurals.rutinas_series_hablado, ejercicio.series, ejercicio.series)
    val repeticionesHablado = pluralStringResource(
        R.plurals.rutinas_repeticiones_hablado,
        ejercicio.repeticionesMin,
        ejercicio.repeticionesMin,
    )
    val resumenHablado = if (carga == null) {
        stringResource(
            R.string.rutinas_ejercicio_resumen_hablado,
            seriesHablado,
            repeticionesHablado,
            resources.descansoHablado(ejercicio.descansoSegundos),
        )
    } else {
        stringResource(
            R.string.rutinas_ejercicio_resumen_hablado_carga,
            seriesHablado,
            repeticionesHablado,
            resources.descansoHablado(ejercicio.descansoSegundos),
            carga,
        )
    }
    val pideRir = stringResource(R.string.rutinas_ejercicio_pide_rir)
    val descSubir = stringResource(R.string.rutinas_ejercicio_subir_cd, nombre)
    val descBajar = stringResource(R.string.rutinas_ejercicio_bajar_cd, nombre)
    val descQuitar = stringResource(R.string.rutinas_ejercicio_quitar_cd, nombre)
    val acciones = accionesDeAccesibilidad(descSubir, descBajar, descQuitar, puedeSubir, puedeBajar, onSubir, onBajar, onQuitar)
    val descripcion = buildString {
        append("$posicion, $nombre, $resumenHablado")
        if (ejercicio.pideRir) append(", $pideRir")
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = descripcion
                customActions = acciones
            },
        onClick = onAbrir,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.rutinas_ejercicio_titulo_posicion, posicion, nombre),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(GlassSpacing.xs))
                Text(text = resumen, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                if (ejercicio.pideRir) {
                    Spacer(Modifier.height(GlassSpacing.s))
                    GlassStatusChip(text = pideRir, tone = GlassStatusTone.Positive)
                }
            }
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
        Spacer(Modifier.height(GlassSpacing.s))
        AccionesDeFila(
            descripcionSubir = descSubir,
            descripcionBajar = descBajar,
            descripcionQuitar = descQuitar,
            puedeSubir = puedeSubir,
            puedeBajar = puedeBajar,
            onSubir = onSubir,
            onBajar = onBajar,
            onQuitar = onQuitar,
        )
    }
}

private val PRESS = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))
private val APERTURAS = Ejercicio("e2", "Aperturas planas con mancuernas", GrupoMuscular("g1", "Pecho"))

@Preview(name = "Día — con ejercicios", widthDp = 360, heightDp = 640)
@Composable
private fun DiaConEjerciciosPreview() {
    GlasserTheme {
        DiaRutinaContent(
            state = ConstructorRutinaUiState(
                nombreAlumno = "Tomás Medina",
                diaActual = 0,
                nombreDiaTexto = "Pecho y tríceps",
                borrador = BorradorRutina(
                    listOf(
                        BorradorDia(
                            "Pecho y tríceps",
                            listOf(
                                BorradorEjercicio(PRESS, 4, 8, 8, 90, 60.0, true),
                                BorradorEjercicio.nuevo(APERTURAS),
                            ),
                        ),
                    ),
                ),
            ),
            snackbarHostState = SnackbarHostState(),
            onVolver = {},
            onNombreChange = {},
            onAgregarEjercicio = {},
            onEditarEjercicio = {},
            onMoverEjercicio = { _, _ -> },
            onQuitarEjercicio = {},
        )
    }
}

@Preview(name = "Día — vacío", widthDp = 360, heightDp = 640)
@Composable
private fun DiaVacioPreview() {
    GlasserTheme {
        DiaRutinaContent(
            state = ConstructorRutinaUiState(
                nombreAlumno = "Tomás Medina",
                diaActual = 0,
                borrador = BorradorRutina(listOf(BorradorDia("Día 1"))),
            ),
            snackbarHostState = SnackbarHostState(),
            onVolver = {},
            onNombreChange = {},
            onAgregarEjercicio = {},
            onEditarEjercicio = {},
            onMoverEjercicio = { _, _ -> },
            onQuitarEjercicio = {},
        )
    }
}
