package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Entrenar: los días de la rutina con sus ejercicios, sin botón para empezar, y los estados sin rutina. */
@RunWith(AndroidJUnit4::class)
class EntrenarContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val conRutina = InicioAlumnoUiState(
        nombre = "Tomás",
        rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
    )

    private fun mostrar(
        state: InicioAlumnoUiState,
        onIrAHoy: () -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                EntrenarContent(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    onIrAHoy = onIrAHoy,
                    onReintentar = onReintentar,
                )
            }
        }
    }

    @Test
    fun listaLosDiasConTodosSusEjerciciosYMarcaElQueToca() {
        mostrar(conRutina)

        rule.onNodeWithText("Tu rutina tiene 2 días.").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("4 ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("4 x 8-12 · descanso 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("3 x 12 · descanso 1 min").assertIsDisplayed()
        rule.onNodeWithText("3 x 10 · sin descanso").assertIsDisplayed()
        rule.onNodeWithText("Extensión de tríceps en polea").assertIsDisplayed()
        rule.onNodeWithText("3 x 10-15 · descanso 45 s").assertIsDisplayed()
        rule.onAllNodesWithText("Te toca").assertCountEquals(1)
    }

    @Test
    fun elSegundoDiaSeMuestraConSuNumeroCuandoNoTieneNombre() {
        mostrar(conRutina)

        rule.onNodeWithText("Día 2").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Dominadas").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 x 6-8 · descanso 2 min").assertIsDisplayed()
    }

    @Test
    fun noHayBotonesParaEmpezarNiContinuar() {
        mostrar(conRutina)

        rule.onNodeWithText("Empezá").assertDoesNotExist()
        rule.onNodeWithText("Continuar").assertDoesNotExist()
    }

    @Test
    fun cadaDiaSeLeeComoUnSoloElementoParaTalkBack() {
        mostrar(conRutina)

        rule.onNodeWithContentDescription(
            "Día 1, Pecho y tríceps, te toca. 4 ejercicios. " +
                "Press de banca plano con barra, 4 series de 8 a 12 repeticiones, descanso 1 minuto 30 segundos. " +
                "Aperturas con mancuernas, 3 series de 12 repeticiones, descanso 1 minuto. " +
                "Fondos en banco, 3 series de 10 repeticiones, sin descanso. " +
                "Extensión de tríceps en polea, 3 series de 10 a 15 repeticiones, descanso 45 segundos.",
        ).assertIsDisplayed()
    }

    @Test
    fun laBarraInferiorMarcaEntrenarYLlevaAHoy() {
        var fueAHoy = 0
        mostrar(conRutina, onIrAHoy = { fueAHoy++ })

        rule.onNodeWithContentDescription("Entrenar, pestaña 2 de 2").assertIsSelected()
        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 2").performClick()

        assertEquals(1, fueAHoy)
    }

    @Test
    fun sinRutinaUsaElTextoDelCoachYPermiteRevisar() {
        var revisiones = 0
        mostrar(
            InicioAlumnoUiState(rutina = EstadoRutinaAlumno.SinRutina),
            onReintentar = { revisiones++ },
        )

        rule.onNodeWithText("Tu coach todavía no te asignó una rutina").assertIsDisplayed()
        rule.onNodeWithText("Volver a revisar").performClick()

        assertEquals(1, revisiones)
    }

    @Test
    fun hastaQueRoomRespondeNoSeDibujaNadaDelContenido() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.Inicializando))

        rule.onNodeWithText("Buscando tu rutina…").assertDoesNotExist()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
        rule.onNodeWithText("Tu rutina tiene 2 días.").assertDoesNotExist()
    }

    @Test
    fun cargandoMuestraLaEspera() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.Cargando))

        rule.onNodeWithText("Buscando tu rutina…").assertIsDisplayed()
    }

    @Test
    fun sinConexionYSinRutinaPideConectarse() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.NuncaDescargadaSinConexion, sinConexion = true))

        rule.onNodeWithText("Todavía no bajamos tu rutina").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun errorDeDescargaOfreceReintentar() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.ErrorDeDescarga))

        rule.onNodeWithText("No pudimos bajar tu rutina").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }
}
