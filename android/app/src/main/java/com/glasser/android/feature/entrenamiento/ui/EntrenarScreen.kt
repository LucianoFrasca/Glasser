package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberResources

/**
 * Pantalla Entrenar: los días de la rutina vigente con todos sus ejercicios, sin gestos para
 * abrirlos, y un "Empezá" explícito por día. [onIrAHoy] y [onIrANutricion] cambian de pestaña; [onSesionIniciada] abre la
 * sesión recién creada y [onContinuar] la que está en curso.
 */
@Composable
fun EntrenarScreen(
    onIrAHoy: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrAPerfil: () -> Unit,
    onSesionIniciada: (entrenamientoId: String, ejercicioRutinaId: String) -> Unit,
    onContinuar: (entrenamientoId: String) -> Unit,
    viewModel: InicioAlumnoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    AvisoPorSnackbar(
        eventos = viewModel.sinConexionAlRevisar,
        mensaje = stringResource(R.string.entrenamiento_snackbar_sin_conexion),
        snackbarHostState = snackbarHostState,
    )

    AvisosDeInicio(
        eventos = viewModel.eventosDeInicio,
        snackbarHostState = snackbarHostState,
        onSesionIniciada = onSesionIniciada,
    )

    EntrenarContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onIrAHoy = onIrAHoy,
        onIrANutricion = onIrANutricion,
        onIrAProgreso = onIrAProgreso,
        onIrAPerfil = onIrAPerfil,
        onEmpezar = viewModel::onEmpezar,
        onContinuar = onContinuar,
        onReintentar = viewModel::onReintentar,
    )
}

@Composable
fun EntrenarContent(
    state: InicioAlumnoUiState,
    snackbarHostState: SnackbarHostState,
    onIrAHoy: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrAPerfil: () -> Unit,
    onEmpezar: (diaRutinaId: String) -> Unit,
    onContinuar: (entrenamientoId: String) -> Unit,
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
                    onIrANutricion = onIrANutricion,
                    onIrAProgreso = onIrAProgreso,
                    onIrAPerfil = onIrAPerfil,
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
                    val entrenamiento = state.entrenamiento
                    if (entrenamiento != null) {
                        item {
                            Text(
                                text = stringResource(R.string.entrenamiento_entrenar_aviso_en_curso),
                                style = MaterialTheme.typography.bodyMedium,
                                color = GlasserTheme.colors.textPrimary,
                            )
                        }
                    }
                    itemsIndexed(dias, key = { _, dia -> dia.id }) { indice, dia ->
                        val enCurso = entrenamiento != null && indice == state.posicionDelDiaEnCurso
                        TarjetaDeDia(
                            dia = dia,
                            posicion = indice + 1,
                            sugerido = indice == rutina.posicionDiaSugerido,
                            enCurso = enCurso,
                            accion = when {
                                entrenamiento == null -> AccionDeDia.Empezar(habilitada = !state.empezando) { onEmpezar(dia.id) }
                                enCurso -> AccionDeDia.Continuar { onContinuar(entrenamiento.id) }
                                else -> AccionDeDia.Bloqueada
                            },
                        )
                    }
                }
            }
            else -> EstadoSinRutina(estado = rutina, revisando = state.revisando, onReintentar = onReintentar)
        }
    }
}

/** Qué hace el botón de la tarjeta de un día (spec 4.6). */
private sealed interface AccionDeDia {

    /** "Empezá" este día; [habilitada] es falso mientras se crea una sesión. */
    data class Empezar(val habilitada: Boolean, val alTocar: () -> Unit) : AccionDeDia

    /** "Continuar" la sesión en curso, que es de este día. */
    data class Continuar(val alTocar: () -> Unit) : AccionDeDia

    /** "Empezá" deshabilitado: hay otra sesión en curso y hay una sola por vez. */
    data object Bloqueada : AccionDeDia
}

/**
 * Un día con todos sus ejercicios. La tarjeta no es clickeable: empezar es un botón explícito, para que
 * tocar la lista nunca cree una sesión sin querer (una sesión creada no se borra y cuenta para el
 * tope por día). El nombre y los chips se apilan con fuente grande y el botón va en su propia fila.
 */
@Composable
private fun TarjetaDeDia(
    dia: DiaDeRutina,
    posicion: Int,
    sugerido: Boolean,
    enCurso: Boolean,
    accion: AccionDeDia,
) {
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
        variant = if (enCurso) GlassCardVariant.Active else GlassCardVariant.Normal,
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
            if (enCurso) {
                GlassStatusChip(
                    text = stringResource(R.string.entrenamiento_chip_en_curso),
                    tone = GlassStatusTone.Info,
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
        Spacer(Modifier.height(GlassSpacing.m))
        val diaHablado = resources.diaHablado(posicion, dia.nombre)
        // La acción que el alumno viene a hacer (el día en curso o el que toca) es un botón primario a ancho
        // completo; en los demás días queda el compacto, alineado a la derecha.
        when {
            accion is AccionDeDia.Continuar -> BotonPrincipalDeDia(
                text = stringResource(R.string.entrenamiento_continuar),
                descripcion = resources.getString(R.string.entrenamiento_continuar_cd, diaHablado),
                onClick = accion.alTocar,
            )
            sugerido && accion is AccionDeDia.Empezar -> BotonPrincipalDeDia(
                text = stringResource(R.string.entrenamiento_empezar),
                descripcion = resources.getString(R.string.entrenamiento_empezar_cd, diaHablado),
                onClick = accion.alTocar,
                enabled = accion.habilitada,
            )
            else -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                BotonCompactoDeDia(accion = accion, diaHablado = diaHablado)
            }
        }
    }
}

/**
 * "Empezá" o "Continuar" del día en curso o del que toca: `GlassPrimaryButton` de 56 dp a ancho completo,
 * dentro de la tarjeta (spec 4.5). El nombre accesible empieza con el texto visible y dice de qué día es.
 */
@Composable
private fun BotonPrincipalDeDia(text: String, descripcion: String, onClick: () -> Unit, enabled: Boolean = true) {
    GlassPrimaryButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    )
}

/**
 * "Empezá" o "Continuar" de un día cualquiera. El nombre accesible empieza con el texto visible y dice de
 * qué día es; deshabilitado explica por qué.
 */
@Composable
private fun BotonCompactoDeDia(accion: AccionDeDia, diaHablado: String) {
    val resources = rememberResources()
    val noDisponible = stringResource(R.string.entrenamiento_entrenar_no_disponible)
    when (accion) {
        is AccionDeDia.Continuar -> GlassCompactButton(
            text = stringResource(R.string.entrenamiento_continuar),
            onClick = accion.alTocar,
            modifier = Modifier.semantics {
                contentDescription = resources.getString(R.string.entrenamiento_continuar_cd, diaHablado)
            },
        )
        is AccionDeDia.Empezar -> GlassCompactButton(
            text = stringResource(R.string.entrenamiento_empezar),
            onClick = accion.alTocar,
            enabled = accion.habilitada,
            modifier = Modifier.semantics {
                contentDescription = resources.getString(R.string.entrenamiento_empezar_cd, diaHablado)
            },
        )
        AccionDeDia.Bloqueada -> GlassCompactButton(
            text = stringResource(R.string.entrenamiento_empezar),
            onClick = {},
            enabled = false,
            modifier = Modifier.semantics {
                contentDescription = resources.getString(R.string.entrenamiento_empezar_cd, diaHablado)
                stateDescription = noDisponible
            },
        )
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
            onIrANutricion = {},
            onIrAProgreso = {},
            onIrAPerfil = {},
            onEmpezar = {},
            onContinuar = {},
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
            onIrANutricion = {},
            onIrAProgreso = {},
            onIrAPerfil = {},
            onEmpezar = {},
            onContinuar = {},
            onReintentar = {},
        )
    }
}
