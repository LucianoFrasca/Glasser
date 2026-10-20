package com.glasser.android.feature.auth.ui

import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionPlaceholderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private val sesion = Sesion(
        id = "u1",
        nombre = "Lucía Pérez",
        email = "lucia@ejemplo.com",
        rol = Rol.ALUMNO,
        coachId = null,
    )

    private var sincronizaciones = 0
    private val sesionRepository = FakeSesionRepository(sesionInicial = sesion).apply {
        alSincronizar = {
            sincronizaciones++
            Result.success(sesion)
        }
    }

    @Test
    fun `al abrirse valida la sesion contra el servidor una vez`() = runTest(mainDispatcherRule.dispatcher) {
        SessionPlaceholderViewModel(sesionRepository)

        assertEquals(1, sincronizaciones)
    }

    @Test
    fun `si la validacion falla sin red la sesion local sigue`() = runTest(mainDispatcherRule.dispatcher) {
        sesionRepository.alSincronizar = { Result.failure(ErrorDeSesion.SinConexion()) }

        SessionPlaceholderViewModel(sesionRepository)

        assertEquals(sesion, sesionRepository.sesionEnMemoria)
    }

    @Test
    fun `cerrar sesion delega el logout al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = SessionPlaceholderViewModel(sesionRepository)

        viewModel.onCerrarSesionClick()

        assertEquals(1, sesionRepository.llamadasLogout)
        assertNull(sesionRepository.sesionEnMemoria)
    }
}
