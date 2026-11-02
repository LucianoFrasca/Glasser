package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.testutil.FakePlanAlimentacionCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.planConUnDesayuno
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntradaPlanAlimentacionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val planes = FakePlanAlimentacionCoachRepository()
    private val viewModel = EntradaPlanAlimentacionViewModel(planes)

    @Test
    fun `arranca sin saber si hay plan`() {
        assertEquals(EntradaAlimentacion.Desconocida, viewModel.estado.value)
    }

    @Test
    fun `con plan vigente dice Editar plan`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.success(planConUnDesayuno()) }

        viewModel.actualizar("a1")
        advanceUntilIdle()

        assertEquals(EntradaAlimentacion.ConPlan, viewModel.estado.value)
    }

    @Test
    fun `un 204 dice Armar plan`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.success(null) }

        viewModel.actualizar("a1")
        advanceUntilIdle()

        assertEquals(EntradaAlimentacion.SinPlan, viewModel.estado.value)
    }

    @Test
    fun `si falla no promete ni armar ni editar`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.failure(ErrorDePlanCoach.SinConexion()) }

        viewModel.actualizar("a1")
        advanceUntilIdle()

        assertEquals(EntradaAlimentacion.Desconocida, viewModel.estado.value)
    }
}
