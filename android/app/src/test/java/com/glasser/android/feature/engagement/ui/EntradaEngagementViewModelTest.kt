package com.glasser.android.feature.engagement.ui

import app.cash.turbine.test
import com.glasser.android.testutil.FakeEngagementCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alertaDePrueba
import com.glasser.android.testutil.alumnoEnTableroDePrueba
import com.glasser.android.testutil.tableroDePrueba
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntradaEngagementViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val coach = FakeEngagementCoachRepository()

    @Test
    fun `cuenta las alertas abiertas del alumno en el tablero cacheado y se actualiza`() = runTest(mainDispatcherRule.dispatcher) {
        coach.tablero.value = tableroDePrueba(
            alumnoEnTableroDePrueba("alumno-1", alertasAbiertas = listOf(alertaDePrueba(id = "al-1"), alertaDePrueba(id = "al-2"))),
        )
        val viewModel = EntradaEngagementViewModel(coach)
        viewModel.iniciar("alumno-1")

        viewModel.alertasAbiertas.test {
            assertEquals(null, awaitItem())
            runCurrent()
            assertEquals(2, awaitItem())

            coach.tablero.value = tableroDePrueba(alumnoEnTableroDePrueba("alumno-1"))
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `si el alumno no esta en el tablero o no hay tablero el contador es null y no se dibuja`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = EntradaEngagementViewModel(coach)
        viewModel.iniciar("alumno-1")

        viewModel.alertasAbiertas.test {
            assertEquals(null, awaitItem())
            coach.tablero.value = tableroDePrueba(alumnoEnTableroDePrueba("otro"))
            runCurrent()
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
