package com.glasser.android.navigation

import app.cash.turbine.test
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SesionNavViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private val sesionDeCoach = Sesion(
        id = "u1",
        nombre = "Lucía Pérez",
        email = "lucia@ejemplo.com",
        rol = Rol.COACH,
        coachId = null,
    )

    @Test
    fun `sin sesion el estado lleva a Login`() = runTest(mainDispatcherRule.dispatcher) {
        val sesionRepository = FakeSesionRepository(sesionInicial = null)
        val viewModel = SesionNavViewModel(sesionRepository)

        viewModel.estado.test {
            assertEquals(InicioState.SinSesion, awaitItem())
        }
    }

    @Test
    fun `con sesion el estado lleva al destino post-login con el rol correspondiente`() = runTest(mainDispatcherRule.dispatcher) {
        val sesionRepository = FakeSesionRepository(sesionInicial = sesionDeCoach)
        val viewModel = SesionNavViewModel(sesionRepository)

        viewModel.estado.test {
            val estado = awaitItem()
            assertTrue(estado is InicioState.ConSesion)
            assertEquals(sesionDeCoach, (estado as InicioState.ConSesion).sesion)
        }
    }

    @Test
    fun `cuando la sesion se cierra el estado vuelve solo a SinSesion`() = runTest(mainDispatcherRule.dispatcher) {
        val sesionRepository = FakeSesionRepository(sesionInicial = sesionDeCoach)
        val viewModel = SesionNavViewModel(sesionRepository)

        viewModel.estado.test {
            assertTrue(awaitItem() is InicioState.ConSesion)

            sesionRepository.emitirSesion(null) // logout o sesión vencida, sin intervención del usuario

            assertEquals(InicioState.SinSesion, awaitItem())
        }
    }
}
