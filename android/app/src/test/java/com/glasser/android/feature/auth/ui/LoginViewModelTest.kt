package com.glasser.android.feature.auth.ui

import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sesionRepository = FakeSesionRepository()
    private val viewModel = LoginViewModel(sesionRepository)

    private val sesionDeCoach = Sesion(
        id = "u1",
        nombre = "Lucía Pérez",
        email = "lucia@ejemplo.com",
        rol = Rol.COACH,
        coachId = null,
    )

    @Test
    fun `estado inicial no tiene datos cargados ni esta cargando`() {
        val estado = viewModel.uiState.value

        assertEquals("", estado.email)
        assertEquals("", estado.password)
        assertFalse(estado.loading)
        assertFalse(estado.emailFormatoInvalido)
        assertNull(estado.error)
        assertFalse(estado.puedeEnviar)
    }

    @Test
    fun `login exitoso deja la carga activa para que la navegacion reemplace la pantalla`() = runTest(mainDispatcherRule.dispatcher) {
        sesionRepository.alLogin = { _, _ -> Result.success(sesionDeCoach) }
        viewModel.onEmailChange(" lucia@ejemplo.com ")
        viewModel.onPasswordChange("una-contraseña")

        viewModel.onIngresarClick()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertTrue(estado.loading)
        assertNull(estado.error)
        assertEquals(listOf("lucia@ejemplo.com" to "una-contraseña"), sesionRepository.loginsRecibidos)
    }

    @Test
    fun `credenciales invalidas muestra el mensaje generico sin distinguir el campo`() = runTest(mainDispatcherRule.dispatcher) {
        sesionRepository.alLogin = { _, _ -> Result.failure(ErrorDeSesion.CredencialesInvalidas()) }
        viewModel.onEmailChange("lucia@ejemplo.com")
        viewModel.onPasswordChange("mal")

        viewModel.onIngresarClick()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertFalse(estado.loading)
        assertEquals(LoginError.Credenciales, estado.error)
    }

    @Test
    fun `sin conexion muestra un error distinto al de credenciales`() = runTest(mainDispatcherRule.dispatcher) {
        sesionRepository.alLogin = { _, _ -> Result.failure(ErrorDeSesion.SinConexion()) }
        viewModel.onEmailChange("lucia@ejemplo.com")
        viewModel.onPasswordChange("una-contraseña")

        viewModel.onIngresarClick()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertFalse(estado.loading)
        assertEquals(LoginError.Red, estado.error)
        assertTrue(estado.error != LoginError.Credenciales)
    }

    @Test
    fun `un error inesperado del servidor muestra el error de servidor`() = runTest(mainDispatcherRule.dispatcher) {
        sesionRepository.alLogin = { _, _ -> Result.failure(ErrorDeSesion.Inesperado()) }
        viewModel.onEmailChange("lucia@ejemplo.com")
        viewModel.onPasswordChange("una-contraseña")

        viewModel.onIngresarClick()
        advanceUntilIdle()

        val estado = viewModel.uiState.value
        assertFalse(estado.loading)
        assertEquals(LoginError.Servidor, estado.error)
    }

    @Test
    fun `email con formato invalido no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.onEmailChange("esto-no-es-un-email")
        viewModel.onPasswordChange("una-contraseña")

        viewModel.onIngresarClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.emailFormatoInvalido)
        assertFalse(viewModel.uiState.value.puedeEnviar)
        assertTrue(sesionRepository.loginsRecibidos.isEmpty())
    }

    @Test
    fun `mientras esta cargando una segunda llamada a ingresar no dispara otro login concurrente`() = runTest(mainDispatcherRule.dispatcher) {
        val loginEnVuelo = CompletableDeferred<Result<Sesion>>()
        sesionRepository.alLogin = { _, _ -> loginEnVuelo.await() }
        viewModel.onEmailChange("lucia@ejemplo.com")
        viewModel.onPasswordChange("una-contraseña")

        viewModel.onIngresarClick()
        runCurrent() // deja que la primera corrutina llegue a loading = true y se suspenda en el login
        assertTrue(viewModel.uiState.value.loading)

        viewModel.onIngresarClick() // segundo toque mientras la primera request sigue en curso
        loginEnVuelo.complete(Result.success(sesionDeCoach))
        advanceUntilIdle()

        assertEquals(1, sesionRepository.loginsRecibidos.size)
    }
}
