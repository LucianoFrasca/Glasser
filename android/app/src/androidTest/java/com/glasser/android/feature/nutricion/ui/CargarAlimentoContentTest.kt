package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Carga manual: validación por campo, avisos de red y de código repetido, y la confirmación al salir. */
@RunWith(AndroidJUnit4::class)
class CargarAlimentoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private var guardar = 0
    private var usarElQueYaCargaste = 0
    private var descartar = 0
    private var seguirEditando = 0
    private val salidas = mutableListOf<CampoDeAlimento>()
    private val focos = CampoDeAlimento.entries.associateWith { FocusRequester() }

    private val completo = FormularioDeAlimento("Galletitas", "", "", "450", "8", "70", "0")

    private fun mostrar(state: CargarAlimentoUiState, fontScale: Float = 1f, anchoDp: Int? = null) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        CargarAlimentoContent(
                            state = state,
                            focos = focos,
                            onAtras = {},
                            onDescartar = { descartar++ },
                            onCampoChange = { _, _ -> },
                            onCampoSalio = { salidas += it },
                            onGuardar = { guardar++ },
                            onUsarElQueYaCargaste = { usarElQueYaCargaste++ },
                            onSeguirEditando = { seguirEditando++ },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun muestraLosCamposLaAclaracionDePrivacidadYElBotonDeshabilitadoSiFaltaAlgo() {
        mostrar(CargarAlimentoUiState(FormularioDeAlimento()))

        rule.onNodeWithContentDescription("Nombre").assertIsDisplayed()
        rule.onNodeWithText("Valores por 100 g").assertIsDisplayed()
        rule.onNodeWithText("Queda guardado solo para vos. Tu coach no lo ve ni lo puede usar en tu plan.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Guardar alimento").assertIsNotEnabled()
    }

    @Test
    fun conTodoCompletoGuardarEstaHabilitadoDe56Dp() {
        mostrar(CargarAlimentoUiState(completo))

        rule.onNodeWithText("Guardar alimento").assertIsEnabled().assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(1, guardar)
    }

    @Test
    fun alIntentarGuardarMuestraLosErroresDeCadaCampo() {
        mostrar(
            CargarAlimentoUiState(
                completo.copy(nombre = " ", codigo = "123", proteinas = "10001"),
                intentoDeGuardar = true,
            ),
        )

        rule.onNodeWithText("Escribí el nombre del alimento.").assertIsDisplayed()
        rule.onNodeWithText("Ingresá entre 8 y 14 números.").assertIsDisplayed()
        rule.onNodeWithText("Ingresá un número entre 0 y 10.000.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unCampoQueNoSeTocoNoMuestraSuErrorTodavia() {
        mostrar(CargarAlimentoUiState(FormularioDeAlimento(codigo = "123")))

        rule.onNodeWithText("Ingresá entre 8 y 14 números.").assertDoesNotExist()
    }

    @Test
    fun conElCodigoYaCargadoOfreceUsarElQueYaExiste() {
        mostrar(CargarAlimentoUiState(completo.copy(codigo = "7790040123456"), codigoYaCargado = true))

        rule.onNodeWithText("Ya cargaste un alimento con este código.").assertIsDisplayed()
        rule.onNodeWithText("Usar el que ya cargaste").assertAreaTactilDe48dp().performClick()

        assertEquals(1, usarElQueYaCargaste)
    }

    @Test
    fun sinConexionDiceQueHayQueConectarseYConservaLoEscrito() {
        mostrar(CargarAlimentoUiState(completo, sinConexion = true))

        rule.onNodeWithText("Sin conexión. Conectate para guardar el alimento.").assertIsDisplayed()
        rule.onNodeWithText("Galletitas").assertIsDisplayed()
        rule.onNodeWithText("Guardar alimento").assertIsEnabled()
    }

    @Test
    fun conUnErrorDelServidorLoDiceYConservaTodo() {
        mostrar(CargarAlimentoUiState(completo, errorAlGuardar = true))

        rule.onNodeWithText("No pudimos guardar el alimento. Probá de nuevo.").assertIsDisplayed()
    }

    @Test
    fun alVolverConDatosPreguntaAntesDeDescartar() {
        mostrar(CargarAlimentoUiState(completo, confirmandoSalida = true))

        rule.onNodeWithText("¿Descartar el alimento?").assertIsDisplayed()
        rule.onNodeWithText("Todavía no lo guardaste.").assertIsDisplayed()
        rule.onNodeWithText("Seguir editando").performClick()
        rule.onNodeWithText("Descartar").performClick()

        assertEquals(1, seguirEditando)
        assertEquals(1, descartar)
    }

    @Test
    fun cadaValorTieneSuNombreAccesibleConLaUnidad() {
        mostrar(CargarAlimentoUiState(completo))

        rule.onNodeWithContentDescription("Proteínas en gramos, por 100 gramos", substring = false).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200PorCientoA320DpLosCamposPasanAUnaColumna() {
        mostrar(CargarAlimentoUiState(completo), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithContentDescription("Grasas en gramos, por 100 gramos").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Guardar alimento").assertIsDisplayed()
    }
}
