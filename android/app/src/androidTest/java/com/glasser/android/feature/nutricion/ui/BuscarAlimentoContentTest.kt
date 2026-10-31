package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Búsqueda de alimentos: sugeridos, resultados, estados y las entradas al escáner y a la Carga manual. */
@RunWith(AndroidJUnit4::class)
class BuscarAlimentoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val elegidos = mutableListOf<String>()
    private val textos = mutableListOf<String>()
    private var escanear = 0
    private var cargarAMano = 0
    private var verMas = 0
    private var limpiar = 0
    private var atras = 0

    private fun alimento(id: String, nombre: String, marca: String? = null) = Alimento(
        id = id,
        nombre = nombre,
        marca = marca,
        codigoBarras = null,
        fuente = FuenteDeAlimento.GLOBAL,
        porciones = listOf(Porcion("p-$id", "100 g", 10_000, Macros(22_000, 1_800, 1_400, 1_100), base = true)),
    )

    private fun mostrar(state: BuscarAlimentoUiState, fontScale: Float = 1f, anchoDp: Int? = null) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        BuscarAlimentoContent(
                            state = state,
                            onAtras = { atras++ },
                            onTextoChange = { textos += it },
                            onLimpiar = { limpiar++ },
                            onElegir = { elegidos += it.id },
                            onVerMas = { verMas++ },
                            onEscanear = { escanear++ },
                            onCargarAMano = { cargarAMano++ },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun sinTextoMuestraDeTuPlanYUsadosAntes() {
        mostrar(
            BuscarAlimentoUiState(
                deTuPlan = listOf(alimento("a", "Pechuga de pollo")),
                usadosAntes = listOf(alimento("b", "Banana", "Granja del Sol")),
            ),
        )

        rule.onNodeWithText("De tu plan").assertIsDisplayed()
        rule.onNodeWithText("Usados antes").assertIsDisplayed()
        rule.onNodeWithText("Granja del Sol · por 100 g").assertIsDisplayed()
        rule.onNodeWithText("Por 100 g").assertIsDisplayed()
        rule.onAllNodesWithText("220 kcal · P 18 · C 14 · G 11").assertCountEquals(2)
    }

    @Test
    fun sinNadaGuardadoDaLaPistaInicial() {
        mostrar(BuscarAlimentoUiState())

        rule.onNodeWithText("Escribí el nombre de un alimento o escaneá su código.").assertIsDisplayed()
    }

    @Test
    fun elCampoTomaElFocoAlAbrirYEscribirAvisaAlViewModel() {
        mostrar(BuscarAlimentoUiState())

        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("ban")

        assertEquals(listOf("ban"), textos)
    }

    @Test
    fun tocarUnResultadoLoEligeYLaFilaEsUnSoloElemento() {
        mostrar(BuscarAlimentoUiState(texto = "mila", resultados = listOf(alimento("m", "Milanesa de pollo", "Granja del Sol"))))

        rule.onNodeWithContentDescription(
            "Milanesa de pollo, Granja del Sol, por 100 g, 220 kilocalorías, 18 de proteínas, 14 de carbohidratos, 11 de grasas",
        ).assertHeightIsAtLeast(64.dp).performClick()

        assertEquals(listOf("m"), elegidos)
    }

    @Test
    fun mientrasBuscaEnLineaMuestraLoLocalYElAvisoSinBloquear() {
        mostrar(
            BuscarAlimentoUiState(
                texto = "ban",
                resultados = listOf(alimento("b", "Banana")),
                buscandoEnLinea = true,
            ),
        )

        rule.onNodeWithText("Buscando…", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Banana").assertIsDisplayed().performClick()
        assertEquals(listOf("b"), elegidos)
    }

    @Test
    fun sinResultadosOfreceCargarloAMano() {
        mostrar(BuscarAlimentoUiState(texto = "zzz"))

        rule.onNodeWithText("No encontramos «zzz»").assertIsDisplayed()
        rule.onNodeWithText("Revisá cómo lo escribiste o escaneá el código del envase.").assertIsDisplayed()
        rule.onNodeWithText("Cargalo a mano").assertAreaTactilDe48dp().performClick()
        assertEquals(1, cargarAMano)
    }

    @Test
    fun sinConexionYConErrorLoDiceYSigueSiendoUtil() {
        mostrar(
            BuscarAlimentoUiState(
                texto = "ban",
                resultados = listOf(alimento("b", "Banana")),
                sinConexion = true,
                errorEnLinea = true,
            ),
        )

        rule.onNodeWithText("Sin conexión. Solo buscamos entre tus alimentos recientes y los de tu plan.").assertIsDisplayed()
        rule.onNodeWithText("No pudimos buscar en línea. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Banana").assertIsDisplayed()
        rule.onNodeWithText("Escanear código").assertIsDisplayed()
    }

    @Test
    fun verMasResultadosSoloApareceSiHayMas() {
        mostrar(BuscarAlimentoUiState(texto = "ban", resultados = listOf(alimento("b", "Banana")), hayMas = true))

        rule.onNodeWithText("Ver más resultados").assertAreaTactilDe48dp().performClick()

        assertEquals(1, verMas)
    }

    @Test
    fun escanearCodigoEstaAlPieDe56DpYLaCruzBorraLoEscrito() {
        mostrar(BuscarAlimentoUiState(texto = "ban"))

        rule.onNodeWithText("Escanear código").assertHeightIsAtLeast(56.dp).performClick()
        rule.onNodeWithContentDescription("Borrar lo escrito").assertAreaTactilDe48dp().performClick()

        assertEquals(1, escanear)
        assertEquals(1, limpiar)
    }

    @Test
    fun conFuenteAl200PorCientoA320DpNadaSeCorta() {
        mostrar(
            BuscarAlimentoUiState(texto = "mila", resultados = listOf(alimento("m", "Milanesa de pollo", "Granja del Sol"))),
            fontScale = 2f,
            anchoDp = 320,
        )

        rule.onNodeWithText("Milanesa de pollo").assertIsDisplayed()
        rule.onNodeWithText("¿No lo encontrás?").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cargalo a mano").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithText("Escanear código").assertIsDisplayed()
    }
}
