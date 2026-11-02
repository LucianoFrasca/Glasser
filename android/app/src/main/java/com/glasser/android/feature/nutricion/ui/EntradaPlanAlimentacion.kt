package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Si el alumno ya tiene plan de alimentación, según el `GET` del plan vigente (spec 13, punto 8). */
sealed interface EntradaAlimentacion {
    /** Todavía no se sabe, o la consulta falló: el botón no promete "Armar" ni "Editar". */
    data object Desconocida : EntradaAlimentacion

    /** `204`: el alumno no tiene plan. */
    data object SinPlan : EntradaAlimentacion

    /** `200`: hay una versión vigente. */
    data object ConPlan : EntradaAlimentacion
}

/**
 * Le dice a la tarjeta "Alimentación" del detalle del alumno si hay plan, con el mismo `GET` que usa el constructor. La
 * tarjeta no se bloquea esperando: si no se sabe, el botón abre el constructor igual, que pide el plan y explica
 * cualquier error.
 */
@HiltViewModel
class EntradaPlanAlimentacionViewModel @Inject constructor(
    private val planRepository: PlanAlimentacionCoachRepository,
) : ViewModel() {

    private val _estado = MutableStateFlow<EntradaAlimentacion>(EntradaAlimentacion.Desconocida)
    val estado: StateFlow<EntradaAlimentacion> = _estado.asStateFlow()

    private var consulta: Job? = null

    /** Vuelve a preguntar si [alumnoId] tiene plan; se llama al abrir el detalle y al volver del constructor. */
    fun actualizar(alumnoId: String) {
        consulta?.cancel()
        consulta = viewModelScope.launch {
            val resultado = withTimeoutOrNull(TIEMPO_MAXIMO_CARGA_DEL_PLAN_MS) { planRepository.vigente(alumnoId) }
            _estado.value = when {
                resultado?.isSuccess != true -> EntradaAlimentacion.Desconocida
                resultado.getOrNull() == null -> EntradaAlimentacion.SinPlan
                else -> EntradaAlimentacion.ConPlan
            }
        }
    }
}

/**
 * La tarjeta "Alimentación" del detalle del alumno (spec 3): un botón "Armar plan" o "Editar plan". El botón es el foco
 * principal y dice a quién pertenece el plan.
 */
@Composable
fun TarjetaDeAlimentacion(
    nombreAlumno: String,
    entrada: EntradaAlimentacion,
    onAbrirPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasserTheme.colors
    val texto = stringResource(
        when (entrada) {
            EntradaAlimentacion.SinPlan -> R.string.plan_entrada_armar
            EntradaAlimentacion.ConPlan -> R.string.plan_entrada_editar
            EntradaAlimentacion.Desconocida -> R.string.plan_entrada_abrir
        },
    )
    val descripcion = stringResource(
        when (entrada) {
            EntradaAlimentacion.SinPlan -> R.string.plan_entrada_armar_cd
            EntradaAlimentacion.ConPlan -> R.string.plan_entrada_editar_cd
            EntradaAlimentacion.Desconocida -> R.string.plan_entrada_abrir_cd
        },
        nombreAlumno,
    )
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.plan_entrada_titulo),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.plan_entrada_subtitulo, nombreAlumno),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        GlassCompactButton(
            text = texto,
            onClick = onAbrirPlan,
            modifier = Modifier.semantics { contentDescription = descripcion },
        )
    }
}

@Preview(name = "Tarjeta Alimentación", widthDp = 360)
@Composable
private fun TarjetaDeAlimentacionPreview() {
    GlasserTheme {
        TarjetaDeAlimentacion(nombreAlumno = "Tomás Medina", entrada = EntradaAlimentacion.ConPlan, onAbrirPlan = {})
    }
}
