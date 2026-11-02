package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassBottomSheet
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.feature.nutricion.domain.LimitesPlan
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.feature.rutinas.ui.rememberResources
import kotlinx.coroutines.delay

/** Espera antes de que TalkBack lea el cálculo, para no leer cada paso de un botón mantenido (spec 7.7). */
private const val ANTIRREBOTE_DEL_CALCULO_MS = 1_000L

/** Lo que suma o resta cada toque de − y +, en porciones (spec 13, pregunta 12). */
private const val PASO_DE_LA_CANTIDAD = 0.5

/**
 * Hoja de parámetros del alimento (spec 7): porción, cantidad con − y +, y el cálculo `cantidad × macros de la porción`.
 * Un valor inválido bloquea el botón, explica el motivo con ícono y texto y no muestra cálculo (nunca "0 kcal"). Con
 * [FormularioAlimento.esEdicion] el botón dice "Guardar cambios" y suma "Quitar alimento".
 */
@Composable
fun ParametrosAlimentoSheet(
    formulario: FormularioAlimento,
    onPorcionElegida: (String) -> Unit,
    onAlternarPorciones: () -> Unit,
    onCantidadChange: (String) -> Unit,
    onCantidadPaso: (Double) -> Unit,
    onConfirmar: () -> Unit,
    onQuitar: () -> Unit,
    onCerrar: () -> Unit,
    devolverFoco: FocusRequester? = null,
) {
    GlassBottomSheet(
        onDismiss = onCerrar,
        devolverFoco = devolverFoco,
        titulo = formulario.nombre,
        cerrarDescripcion = stringResource(R.string.plan_cerrar_cd),
        pie = {
            GlassPrimaryButton(
                text = stringResource(if (formulario.esEdicion) R.string.plan_parametros_guardar else R.string.plan_parametros_agregar),
                onClick = onConfirmar,
                enabled = formulario.puedeConfirmar,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        SelectorDePorcion(formulario, onPorcionElegida, onAlternarPorciones)
        Spacer(Modifier.height(GlassSpacing.l))
        CantidadDelAlimento(formulario, onCantidadChange, onCantidadPaso)
        CalculoDelAlimento(formulario)
        if (formulario.esEdicion) {
            Spacer(Modifier.height(GlassSpacing.s))
            GlassTextButton(
                text = stringResource(R.string.plan_parametros_quitar),
                onClick = onQuitar,
                icon = R.drawable.ic_trash,
            )
        }
        Spacer(Modifier.height(GlassSpacing.s))
    }
}

@Composable
private fun SelectorDePorcion(
    formulario: FormularioAlimento,
    onPorcionElegida: (String) -> Unit,
    onAlternar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val elegida = formulario.porcion
    val varias = formulario.porciones.size > 1
    Text(
        text = stringResource(R.string.plan_parametros_porcion),
        style = MaterialTheme.typography.labelMedium,
        color = colors.textSecondary,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(GlassSpacing.xs))
    val descripcion = elegida?.descripcion.orEmpty()
    val descripcionHablada = stringResource(R.string.plan_parametros_porcion_cd, descripcion)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { if (varias) contentDescription = descripcionHablada },
        variant = GlassCardVariant.Small,
        onClick = if (varias) onAlternar else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
            Text(
                text = descripcion,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (varias) {
                GlassIcon(
                    icon = if (formulario.eligiendoPorcion) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
                    tint = colors.textSecondary,
                    size = 24.dp,
                )
            }
        }
    }
    if (varias && formulario.eligiendoPorcion) {
        Spacer(Modifier.height(GlassSpacing.s))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            formulario.porciones.forEachIndexed { indice, porcion ->
                FilaDePorcion(
                    porcion = porcion,
                    posicion = indice + 1,
                    total = formulario.porciones.size,
                    seleccionada = porcion.id == formulario.porcionId,
                    detalle = resources.macrosDelPlan(porcion.macros),
                    onClick = { onPorcionElegida(porcion.id) },
                )
            }
        }
    } else if (!varias && !formulario.porcionesCompletas) {
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = stringResource(R.string.plan_parametros_porcion_unica),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun FilaDePorcion(porcion: Porcion, posicion: Int, total: Int, seleccionada: Boolean, detalle: String, onClick: () -> Unit) {
    val hablado = stringResource(
        if (seleccionada) R.string.plan_parametros_porcion_opcion_seleccionada else R.string.plan_parametros_porcion_opcion,
        porcion.descripcion,
        posicion,
        total,
    )
    FilaSeleccionable(
        titulo = porcion.descripcion,
        detalle = detalle,
        seleccionada = seleccionada,
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = hablado },
    )
}

@Composable
private fun CantidadDelAlimento(
    formulario: FormularioAlimento,
    onCantidadChange: (String) -> Unit,
    onCantidadPaso: (Double) -> Unit,
) {
    val error = formulario.error?.let { stringResource(it.texto()) }
    val valor = (formulario.cantidadCentesimas ?: 0L) / 100.0
    val textoDelValor = formulario.cantidadCentesimas?.let(::formatearCentesimas) ?: stringResource(R.string.plan_parametros_sin_valor)
    GlassNumericField(
        value = formulario.cantidadTexto,
        onValueChange = onCantidadChange,
        label = stringResource(R.string.plan_parametros_cantidad),
        modifier = Modifier.fillMaxWidth(),
        keyboardType = KeyboardType.Decimal,
        errorMessage = error,
        placeholder = null,
        accessibilityLabel = stringResource(R.string.plan_parametros_cantidad_cd, formulario.nombre),
        assertiveError = true,
    )
    Spacer(Modifier.height(GlassSpacing.m))
    GlassStepper(
        value = valor,
        onValueChange = onCantidadPaso,
        valueText = textoDelValor,
        valueDescription = if (formulario.cantidadCentesimas != null) {
            stringResource(R.string.plan_parametros_cantidad_hablada, textoDelValor)
        } else {
            stringResource(R.string.plan_parametros_cantidad_sin_valor)
        },
        decreaseLabel = stringResource(R.string.plan_parametros_restar_cd),
        increaseLabel = stringResource(R.string.plan_parametros_sumar_cd),
        modifier = Modifier.fillMaxWidth(),
        step = PASO_DE_LA_CANTIDAD,
        min = PASO_DE_LA_CANTIDAD,
        max = LimitesPlan.CANTIDAD_MAX_CENTESIMAS / 100.0,
    )
}

/** El cálculo `cantidad × macros de la porción`; con una cantidad inválida no se muestra nada (spec 7.4). */
@Composable
private fun CalculoDelAlimento(formulario: FormularioAlimento) {
    val macros = formulario.macros ?: return
    val resources = rememberResources()
    val hablado = resources.macrosDelPlanHablados(macros)
    var anunciado by remember { mutableStateOf(hablado) }
    LaunchedEffect(hablado) {
        delay(ANTIRREBOTE_DEL_CALCULO_MS)
        anunciado = hablado
    }
    Spacer(Modifier.height(GlassSpacing.m))
    Text(
        text = resources.macrosDelPlan(macros),
        style = MaterialTheme.typography.titleSmall,
        color = GlasserTheme.colors.textPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = anunciado
            },
    )
}

private fun ErrorDeParametros.texto(): Int = when (this) {
    ErrorDeParametros.CantidadVacia -> R.string.plan_parametros_error_vacia
    ErrorDeParametros.CantidadCero -> R.string.plan_parametros_error_cero
    ErrorDeParametros.CantidadExcedeMaximo -> R.string.plan_parametros_error_maximo
    ErrorDeParametros.CantidadFormatoInvalido -> R.string.plan_parametros_error_formato
}
