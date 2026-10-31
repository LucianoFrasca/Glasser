package com.glasser.android.feature.nutricion.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.feature.entrenamiento.ui.ESCALA_DE_FUENTE_GRANDE
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.AlimentoRegistrado
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.rutinas.ui.rememberResources

/** Comidas con nombre masculino: "Registraste el almuerzo". */
private val COMIDAS_MASCULINAS = setOf("desayuno", "almuerzo", "brunch")

/** Comidas con nombre femenino: "Registraste la merienda". */
private val COMIDAS_FEMENINAS = setOf("merienda", "cena", "colación", "colacion", "media mañana", "media manana")

/**
 * "Registraste el almuerzo" o "Registraste la merienda" (spec 3.8). Los nombres los carga el coach: si no es uno
 * de los conocidos, no se adivina el género y dice "Registraste la comida".
 */
internal fun Resources.avisoDeRegistro(nombre: String): String {
    val minuscula = nombre.trim().lowercase()
    return when (minuscula) {
        in COMIDAS_MASCULINAS -> getString(R.string.nutricion_registraste_el, minuscula)
        in COMIDAS_FEMENINAS -> getString(R.string.nutricion_registraste_la, minuscula)
        else -> getString(R.string.nutricion_registraste_comida)
    }
}

/** "150 g", "1 porción" o "1,5 porciones" ([hablado]: "150 gramos"), según la unidad en que se edita el alimento. */
internal fun Resources.cantidadEnTexto(alimento: AlimentoPlanificado, cantidadCentesimas: Long, hablado: Boolean = false): String =
    when (alimento.unidad) {
        UnidadDeCantidad.GRAMOS -> getString(
            if (hablado) R.string.nutricion_cantidad_gramos_hablado else R.string.nutricion_cantidad_gramos,
            formatearCentesimas(alimento.enUnidadVisible(cantidadCentesimas)),
        )
        UnidadDeCantidad.PORCIONES -> getQuantityString(
            R.plurals.nutricion_cantidad_porciones,
            if (cantidadCentesimas == UNA_PORCION) 1 else 2,
            formatearCentesimas(cantidadCentesimas),
        )
    }

private const val UNA_PORCION = 100L

/** "Pechuga de pollo · 150 g" ([hablado]: "Pechuga de pollo, 150 gramos"). */
internal fun Resources.alimentoEnLinea(alimento: AlimentoPlanificado, hablado: Boolean = false): String = getString(
    if (hablado) R.string.nutricion_alimento_hablado else R.string.nutricion_alimento_linea,
    alimento.nombre,
    cantidadEnTexto(alimento, alimento.cantidadCentesimas, hablado),
)

/**
 * La línea fija del disclaimer (RNF-28, spec 0.7): `bodySmall` en `textSecondary` con `ic_info` decorativo. No se
 * cierra ni se oculta.
 */
@Composable
internal fun DisclaimerDeNutricion(modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        GlassIcon(
            icon = R.drawable.ic_info,
            tint = GlasserTheme.colors.textSecondary,
            size = 16.dp,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.width(GlassSpacing.s))
        Text(
            text = stringResource(R.string.nutricion_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

/**
 * Título y cuerpo centrados, sin botón: el día sin comidas (spec 3.6) y la comida que no existe. Ocupa el resto de
 * la pantalla y, con fuente grande, scrollea.
 */
@Composable
internal fun ColumnScope.MensajeSinAccion(titulo: String, cuerpo: String) {
    val colors = GlasserTheme.colors
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = cuerpo,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * La tarjeta "Tus comidas de hoy" de Hoy (spec 1): un atajo de lectura que abre Nutrición. Toda la tarjeta es un
 * solo destino táctil; no registra nada. Con fuente grande el chevron se va para que el texto tenga el ancho.
 */
@Composable
fun TarjetaDeComidasDeHoy(comidas: ComidasDeHoy, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val faltan = comidas.kcalDeDiferencia?.let { resources.diferenciaDeKcal(it, comidas.kcalAsignadas) }
    val proxima = comidas.proxima?.let { stringResource(R.string.nutricion_hoy_proxima, it) }
    val resumen = if (proxima == null) {
        stringResource(R.string.nutricion_todas_registradas)
    } else {
        listOfNotNull(faltan, proxima).joinToString(". ") + "."
    }
    val descripcion = stringResource(R.string.nutricion_hoy_cd, resumen)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nutricion_hoy_titulo),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(GlassSpacing.xs))
                if (proxima == null) {
                    Text(
                        text = stringResource(R.string.nutricion_todas_registradas),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                } else {
                    faltan?.let {
                        Text(text = it, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    }
                    Text(text = proxima, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
            if (LocalDensity.current.fontScale < ESCALA_DE_FUENTE_GRANDE) {
                Spacer(Modifier.width(GlassSpacing.s))
                GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
            }
        }
    }
}

/** "Te faltan 860 kcal", "Te pasaste 120 kcal" o "Llegaste a tus 2.100 kcal"; [diferencia] es asignado menos consumido. */
internal fun Resources.diferenciaDeKcal(diferencia: Long, asignadas: Long): String = when {
    diferencia > 0 -> getString(R.string.nutricion_comparativa_faltan, conMiles(diferencia))
    diferencia < 0 -> getString(R.string.nutricion_comparativa_pasaste, conMiles(-diferencia))
    else -> getString(R.string.nutricion_comparativa_llegaste, conMiles(asignadas))
}

/** El alimento registrado con la forma de un planificado, para mostrar su cantidad con las mismas reglas de unidad. */
internal fun AlimentoRegistrado.comoPlanificado(): AlimentoPlanificado = AlimentoPlanificado(
    id = nombre,
    alimentoId = nombre,
    nombre = nombre,
    marca = null,
    porcionId = "",
    porcionDescripcion = porcionDescripcion.orEmpty(),
    porcionGramosCentesimas = porcionGramosCentesimas ?: 0,
    cantidadCentesimas = cantidadCentesimas,
    macros = macros ?: Macros.CERO,
    macrosPorcion = null,
)
