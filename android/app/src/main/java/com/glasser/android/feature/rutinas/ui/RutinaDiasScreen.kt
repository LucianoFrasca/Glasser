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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular

/** Cantidad de problemas que se enumeran en el aviso antes de resumir con "y n más". */
private const val PROBLEMAS_VISIBLES = 3

/**
 * Pantalla A del constructor: la lista de días de la rutina. [onSalir] abandona todo el constructor
 * (el borrador se descarta); [onAbrirDia] navega a la pantalla del día abierto en el ViewModel.
 */
@Composable
fun RutinaDiasScreen(
    onSalir: () -> Unit,
    onAbrirDia: () -> Unit,
    viewModel: ConstructorRutinaViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var mostrarDescartar by rememberSaveable { mutableStateOf(false) }
    val resources = rememberResources()
    val avisarMovimiento = rememberAvisoDeMovimiento(LocalHapticFeedback.current)

    AvisosDeBaja(viewModel.eventos, snackbarHostState, viewModel::deshacerQuitar)

    val pedirSalida = { if (state.hayCambios) mostrarDescartar = true else onSalir() }
    BackHandler(enabled = state.hayCambios && !mostrarDescartar) { mostrarDescartar = true }

    RutinaDiasContent(
        state = state,
        snackbarHostState = snackbarHostState,
        mostrarDescartar = mostrarDescartar,
        onVolver = pedirSalida,
        onAgregarDia = { if (viewModel.agregarDia()) onAbrirDia() },
        onAbrirDia = { indice ->
            viewModel.abrirDia(indice)
            onAbrirDia()
        },
        onMoverDia = { indice, delta ->
            val dia = state.borrador.dias.getOrNull(indice)
            if (dia != null && viewModel.moverDia(indice, delta)) {
                val destino = indice + delta
                avisarMovimiento(
                    resources.getString(
                        R.string.rutinas_movido_anuncio,
                        resources.etiquetaDia(destino + 1, dia.nombre),
                        destino + 1,
                        state.borrador.dias.size,
                    ),
                )
            }
        },
        onQuitarDia = viewModel::quitarDia,
        onConfirmarQuitarDia = viewModel::confirmarQuitarDia,
        onCancelarQuitarDia = viewModel::cancelarQuitarDia,
        onSeguirEditando = { mostrarDescartar = false },
        onDescartar = {
            mostrarDescartar = false
            onSalir()
        },
    )
}

@Composable
fun RutinaDiasContent(
    state: ConstructorRutinaUiState,
    snackbarHostState: SnackbarHostState,
    mostrarDescartar: Boolean,
    onVolver: () -> Unit,
    onAgregarDia: () -> Unit,
    onAbrirDia: (Int) -> Unit,
    onMoverDia: (indice: Int, delta: Int) -> Unit,
    onQuitarDia: (Int) -> Unit,
    onConfirmarQuitarDia: () -> Unit,
    onCancelarQuitarDia: () -> Unit,
    onSeguirEditando: () -> Unit,
    onDescartar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val dias = state.borrador.dias
    val titulo = state.nombreAlumno?.let { stringResource(R.string.rutinas_dias_titulo, it) }
        ?: stringResource(R.string.rutinas_dias_titulo_sin_nombre)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = titulo,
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
        if (dias.isEmpty()) {
            DiasVacio(nombreAlumno = state.nombreAlumno, onAgregarDia = onAgregarDia)
        } else {
            Text(
                text = resumen(state),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.m))
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                dias.forEachIndexed { indice, dia ->
                    DiaCard(
                        posicion = indice + 1,
                        dia = dia,
                        puedeSubir = indice > 0,
                        puedeBajar = indice < dias.lastIndex,
                        onAbrir = { onAbrirDia(indice) },
                        onSubir = { onMoverDia(indice, -1) },
                        onBajar = { onMoverDia(indice, 1) },
                        onQuitar = { onQuitarDia(indice) },
                    )
                }
            }
            Spacer(Modifier.height(GlassSpacing.l))
            GlassCompactButton(
                text = stringResource(R.string.rutinas_dias_agregar),
                onClick = onAgregarDia,
                enabled = state.puedeAgregarDia,
            )
            if (!state.puedeAgregarDia) {
                Spacer(Modifier.height(GlassSpacing.s))
                Text(
                    text = stringResource(R.string.rutinas_dias_tope),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (state.validacionVisible) ProblemasDeLaRutina(state)
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
        // El guardado se conecta en la parte 8b; hasta entonces el botón existe pero no se puede tocar.
        GlassPrimaryButton(
            text = stringResource(R.string.rutinas_guardar),
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(R.string.rutinas_guardar_ayuda),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    val diaPorQuitar = state.diaPorQuitar?.let { dias.getOrNull(it)?.let { dia -> it to dia } }
    if (diaPorQuitar != null) {
        val (indice, dia) = diaPorQuitar
        val cantidad = dia.ejercicios.size
        GlassDialog(
            onDismiss = onCancelarQuitarDia,
            titulo = stringResource(R.string.rutinas_dia_quitar_titulo, stringResource(R.string.rutinas_dia_etiqueta, indice + 1)),
            contenido = {
                Text(
                    text = pluralStringResource(R.plurals.rutinas_dia_quitar_cuerpo, cantidad, cantidad),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_dia_quitar_cancelar), onClick = onCancelarQuitarDia)
                GlassDestructiveButton(
                    text = stringResource(R.string.rutinas_dia_quitar_confirmar),
                    onClick = onConfirmarQuitarDia,
                    modifier = Modifier,
                )
            },
        )
    }

    if (mostrarDescartar) {
        GlassDialog(
            onDismiss = onSeguirEditando,
            titulo = stringResource(R.string.rutinas_descartar_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.rutinas_descartar_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_descartar_seguir), onClick = onSeguirEditando)
                GlassDestructiveButton(
                    text = stringResource(R.string.rutinas_descartar_confirmar),
                    onClick = onDescartar,
                    modifier = Modifier,
                )
            },
        )
    }
}

@Composable
private fun resumen(state: ConstructorRutinaUiState): String {
    val dias = state.borrador.dias.size
    val ejercicios = state.cantidadDeEjercicios
    return stringResource(
        R.string.rutinas_dias_resumen,
        pluralStringResource(R.plurals.rutinas_dias_cantidad, dias, dias),
        pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, ejercicios, ejercicios),
    )
}

@Composable
private fun DiasVacio(nombreAlumno: String?, onAgregarDia: () -> Unit) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(R.string.rutinas_dias_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = if (nombreAlumno != null) {
            stringResource(R.string.rutinas_dias_vacio_cuerpo, nombreAlumno)
        } else {
            stringResource(R.string.rutinas_dias_vacio_cuerpo_sin_nombre)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(R.string.rutinas_dias_agregar),
        onClick = onAgregarDia,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProblemasDeLaRutina(state: ConstructorRutinaUiState) {
    val resources = rememberResources()
    val dias = state.borrador.dias
    val problemas = buildList {
        state.diasSinEjercicios.forEach { add(resources.getString(R.string.rutinas_validacion_dia_sin_ejercicios, resources.numeroDeDia(it + 1))) }
        state.diasConNombreInvalido.forEach { add(resources.getString(R.string.rutinas_validacion_dia_nombre, resources.numeroDeDia(it + 1))) }
    }
    if (problemas.isEmpty() || dias.isEmpty()) return
    val visibles = problemas.take(PROBLEMAS_VISIBLES)
    val restantes = problemas.size - visibles.size
    val detalle = buildList {
        addAll(visibles)
        if (restantes > 0) add(resources.getString(R.string.rutinas_validacion_y_mas, restantes))
    }.joinToString("\n")
    Spacer(Modifier.height(GlassSpacing.l))
    GlassErrorBanner(
        message = resources.getString(R.string.rutinas_validacion_titulo) + "\n" + detalle,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DiaCard(
    posicion: Int,
    dia: BorradorDia,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onAbrir: () -> Unit,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val etiqueta = etiquetaDia(posicion, dia.nombre)
    val numero = stringResource(R.string.rutinas_dia_etiqueta, posicion)
    val cantidad = dia.ejercicios.size
    val cantidadTexto = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, cantidad, cantidad)
    val descSubir = stringResource(R.string.rutinas_dia_subir_cd, numero)
    val descBajar = stringResource(R.string.rutinas_dia_bajar_cd, numero)
    val descQuitar = stringResource(R.string.rutinas_dia_quitar_cd, numero)
    val acciones = accionesDeAccesibilidad(descSubir, descBajar, descQuitar, puedeSubir, puedeBajar, onSubir, onBajar, onQuitar)
    val descripcion = if (cantidad == 0) {
        "$etiqueta, ${stringResource(R.string.rutinas_dia_sin_ejercicios)}"
    } else {
        "$etiqueta, $cantidadTexto"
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
                Text(text = etiqueta, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                if (cantidad == 0) {
                    GlassStatusChip(text = stringResource(R.string.rutinas_dia_sin_ejercicios))
                } else {
                    Text(text = cantidadTexto, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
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

private val EJEMPLO = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

@Preview(name = "Rutina — vacía", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasVaciaPreview() {
    GlasserTheme {
        RutinaDiasContent(
            state = ConstructorRutinaUiState(nombreAlumno = "Tomás Medina"),
            snackbarHostState = SnackbarHostState(),
            mostrarDescartar = false,
            onVolver = {},
            onAgregarDia = {},
            onAbrirDia = {},
            onMoverDia = { _, _ -> },
            onQuitarDia = {},
            onConfirmarQuitarDia = {},
            onCancelarQuitarDia = {},
            onSeguirEditando = {},
            onDescartar = {},
        )
    }
}

@Preview(name = "Rutina — con días", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasConDiasPreview() {
    GlasserTheme {
        RutinaDiasContent(
            state = ConstructorRutinaUiState(
                nombreAlumno = "Tomás Medina",
                validacionVisible = true,
                borrador = BorradorRutina(
                    listOf(
                        BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(EJEMPLO))),
                        BorradorDia("Día 2"),
                    ),
                ),
            ),
            snackbarHostState = SnackbarHostState(),
            mostrarDescartar = false,
            onVolver = {},
            onAgregarDia = {},
            onAbrirDia = {},
            onMoverDia = { _, _ -> },
            onQuitarDia = {},
            onConfirmarQuitarDia = {},
            onCancelarQuitarDia = {},
            onSeguirEditando = {},
            onDescartar = {},
        )
    }
}
