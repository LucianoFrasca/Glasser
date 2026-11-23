package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.entrenamiento.ui.MarcaDeEnvio
import com.glasser.android.feature.nutricion.domain.AlimentoRegistrado
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.testutil.alimentoPlanificadoUi
import com.glasser.android.testutil.assertAreaTactilDe48dp
import com.glasser.android.testutil.comidaUi
import com.glasser.android.testutil.registradaUi
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Nutrición: la comparativa, las tarjetas de comida, "Comí lo asignado" en un toque, el estado de envío, el
 * disclaimer permanente y los estados sin plan, de espera, de error y sin conexión.
 */
@RunWith(AndroidJUnit4::class)
class NutricionContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val pendienteProxima = EstadoDeComida.Pendiente(proxima = true, registrando = false)
    private val pendiente = EstadoDeComida.Pendiente(proxima = false, registrando = false)

    private val asignado = Macros(210_000, 15_000, 23_000, 7_000)
    private val consumido = Macros(124_000, 8_200, 14_000, 3_100)

    private fun dia(
        vararg comidas: ComidaDelDia,
        asignado: Macros = this.asignado,
        consumido: Macros = this.consumido,
        registradas: Int = comidas.count { it.estado is EstadoDeComida.Registrada },
        libres: Int = 0,
    ) = EstadoDelPlan.ConComidas(
        fecha = LocalDate.of(2026, 10, 29),
        comparativa = ComparativaDelDia(asignado, consumido, registradas, libres),
        comidas = comidas.toList(),
    )

    private val conComidas = NutricionUiState(
        plan = dia(
            comidaUi("c-1", "Desayuno", registradaUi("c-1", "Desayuno")),
            comidaUi("c-2", "Almuerzo", pendienteProxima),
            comidaUi("c-3", "Merienda", pendiente),
        ),
    )

    private fun mostrar(
        state: NutricionUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onIrAHoy: () -> Unit = {},
        onIrAEntrenar: () -> Unit = {},
        onComiLoAsignado: (String) -> Unit = {},
        onCambiar: (String) -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    NutricionContent(
                        state = state,
                        snackbarHostState = SnackbarHostState(),
                        onIrAHoy = onIrAHoy,
                        onIrAEntrenar = onIrAEntrenar,
                        onIrAProgreso = {},
                        onIrAPerfil = {},
                        onComiLoAsignado = onComiLoAsignado,
                        onCambiar = onCambiar,
                        onReintentar = onReintentar,
                    )
                }
            }
        }
    }

    @Composable
    private fun Tema(fontScale: Float, content: @Composable () -> Unit) = GlasserTheme {
        CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, fontScale),
            content = content,
        )
    }

    private val disclaimer = "Los valores son orientativos y no reemplazan la consulta profesional."

    // region Estados

    @Test
    fun hastaQueRoomRespondeNoSeDibujaNadaDelContenidoPeroElDisclaimerSigue() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.Inicializando))

        rule.onNodeWithText(disclaimer).assertIsDisplayed()
        rule.onNodeWithText("Buscando tu plan…").assertDoesNotExist()
        rule.onNodeWithText("Comí lo asignado").assertDoesNotExist()
    }

    @Test
    fun cargandoMuestraLaEsperaSinBotonesYSeAnunciaParaTalkBack() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.Cargando))

        rule.onNodeWithText("Buscando tu plan…").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("Buscando tu plan…"),
        ).assertIsDisplayed()
    }

    @Test
    fun sinPlanDiceQueElCoachTodaviaNoAsignoUnoYPermiteRevisar() {
        var revisiones = 0
        mostrar(NutricionUiState(plan = EstadoDelPlan.SinPlan), onReintentar = { revisiones++ })

        rule.onNodeWithText("Tu coach todavía no te asignó un plan de alimentación").assertIsDisplayed()
        rule.onNodeWithText("Cuando lo arme, lo vas a ver acá.").assertIsDisplayed()
        rule.onNodeWithText(disclaimer).assertIsDisplayed()
        rule.onNodeWithText("Volver a revisar").performClick()

        assertEquals(1, revisiones)
    }

    @Test
    fun mientrasRevisaElBotonNoSePuedeTocar() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.SinPlan, revisando = true))

        rule.onNodeWithContentDescription("Volver a revisar").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun sinConexionYSinPlanPideConectarseUnaVez() {
        var reintentos = 0
        mostrar(NutricionUiState(plan = EstadoDelPlan.NuncaDescargadaSinConexion), onReintentar = { reintentos++ })

        rule.onNodeWithText("Todavía no bajamos tu plan").assertIsDisplayed()
        rule.onNodeWithText("Conectate una vez para descargarlo. Después lo vas a poder usar sin conexión.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun errorAlDescargarOfreceReintentar() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.ErrorDeDescarga))

        rule.onNodeWithText("No pudimos bajar tu plan").assertIsDisplayed()
        rule.onNodeWithText("Probá de nuevo en un rato.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun unDiaSinComidasLoDiceSinBotonesYSinComparativa() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.DiaSinComidas))

        rule.onNodeWithText("Hoy no tenés comidas asignadas").assertIsDisplayed()
        rule.onNodeWithText("Tu plan no incluye comidas para este día.").assertIsDisplayed()
        rule.onNodeWithText("Volver a revisar").assertDoesNotExist()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
        rule.onNodeWithText("Hoy · jueves").assertDoesNotExist()
    }

    // endregion

    // region Disclaimer

    @Test
    fun elDisclaimerEstaSiempreVisibleDebajoDelTituloYSinPoderCerrarse() {
        mostrar(conComidas)

        rule.onNodeWithText(disclaimer).assertIsDisplayed()
        rule.onNodeWithText("Cerrar").assertDoesNotExist()
        rule.onNodeWithText("No volver a mostrar").assertDoesNotExist()
    }

    // endregion

    // region Comparativa

    @Test
    fun laComparativaMuestraKcalYLosTresMacrosConTextoAdemasDeLasBarras() {
        mostrar(conComidas)

        rule.onNodeWithText("Hoy · jueves").assertIsDisplayed()
        rule.onNodeWithText("Te faltan 860 kcal").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("1.240 de 2.100 kcal").assertIsDisplayed()
        rule.onNodeWithText("Proteínas").assertIsDisplayed()
        rule.onNodeWithText("82 de 150 g").assertIsDisplayed()
        rule.onNodeWithText("Carbohidratos").assertIsDisplayed()
        rule.onNodeWithText("140 de 230 g").assertIsDisplayed()
        rule.onNodeWithText("Grasas").assertIsDisplayed()
        rule.onNodeWithText("31 de 70 g").assertIsDisplayed()
    }

    @Test
    fun laComparativaSeLeeComoUnSoloFocoParaTalkBack() {
        mostrar(conComidas)

        rule.onNodeWithContentDescription(
            "Hoy, jueves. Te faltan 860 kcal: 1.240 de 2.100 kilocalorías. Proteínas, 82 de 150 gramos. " +
                "Carbohidratos, 140 de 230 gramos. Grasas, 31 de 70 gramos.",
        ).assertIsDisplayed()
    }

    @Test
    fun siSePasoLoDiceEnTextoNeutroConLaCantidad() {
        mostrar(NutricionUiState(plan = dia(comidaUi("c-1", "Almuerzo", pendienteProxima), consumido = Macros(222_000, 16_000, 25_000, 8_000))))

        rule.onNodeWithText("Te pasaste 120 kcal").assertIsDisplayed()
        rule.onNodeWithText("2.220 de 2.100 kcal").assertIsDisplayed()
        rule.onNodeWithText("160 de 150 g").assertIsDisplayed()
    }

    @Test
    fun alLlegarJustoDiceCuantasKcalSonLasAsignadas() {
        mostrar(NutricionUiState(plan = dia(comidaUi("c-1", "Almuerzo", pendienteProxima), consumido = asignado)))

        rule.onNodeWithText("Llegaste a tus 2.100 kcal").assertIsDisplayed()
    }

    @Test
    fun sinNadaRegistradoElCeroEsUnConsumoReal() {
        mostrar(NutricionUiState(plan = dia(comidaUi("c-1", "Almuerzo", pendienteProxima), consumido = Macros.CERO)))

        rule.onNodeWithText("Te faltan 2.100 kcal").assertIsDisplayed()
        rule.onNodeWithText("0 de 2.100 kcal").assertIsDisplayed()
    }

    @Test
    fun conSoloComidasLibresNoMuestraUnCeroConsumidoYAclaraQueNoSuman() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi("c-1", "Almuerzo", registradaUi("c-1", "Almuerzo", ModalidadDeComida.LIBRE)),
                    comidaUi("c-2", "Cena", pendienteProxima),
                    consumido = Macros.CERO,
                    libres = 1,
                ),
            ),
        )

        rule.onNodeWithText("Todavía no sumaste macros.").assertIsDisplayed()
        rule.onNodeWithText("Te faltan", substring = true).assertDoesNotExist()
        rule.onNodeWithText("0 de", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Asignadas: 2.100 kcal").assertIsDisplayed()
        rule.onNodeWithText("1 comida libre no suma macros.").assertIsDisplayed()
    }

    @Test
    fun conVariasLibresUsaElPlural() {
        mostrar(NutricionUiState(plan = dia(comidaUi("c-1", "Cena", pendienteProxima), libres = 2, registradas = 3)))

        rule.onNodeWithText("2 comidas libres no suman macros.").assertIsDisplayed()
    }

    // endregion

    // region Tarjetas

    @Test
    fun laProximaPendienteTieneElBotonGrandeALargoCompletoYLasOtrasElCompacto() {
        mostrar(conComidas)

        val grande = rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo")
        grande.assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        val compacto = rule.onNodeWithContentDescription("Comí lo asignado en Merienda")
        compacto.performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Cambiar Almuerzo").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Cambiar Merienda").performScrollTo().assertAreaTactilDe48dp()
    }

    @Test
    fun comiLoAsignadoEsUnSoloToqueQueNoPideConfirmacion() {
        val registradas = mutableListOf<String>()
        mostrar(conComidas, onComiLoAsignado = { registradas += it })

        rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo").performClick()

        assertEquals(listOf("c-2"), registradas)
        rule.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun comiLoAsignadoDeUnaComidaQueNoEsLaProximaTambienEsUnToque() {
        val registradas = mutableListOf<String>()
        mostrar(conComidas, onComiLoAsignado = { registradas += it })

        rule.onNodeWithContentDescription("Comí lo asignado en Merienda").performScrollTo().performClick()

        assertEquals(listOf("c-3"), registradas)
    }

    @Test
    fun mientrasSeRegistraElBotonNoSePuedeVolverATocar() {
        mostrar(
            NutricionUiState(
                plan = dia(comidaUi("c-1", "Almuerzo", EstadoDeComida.Pendiente(proxima = true, registrando = true))),
            ),
        )

        rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo").assertIsNotEnabled()
    }

    @Test
    fun cambiarAbreRegistrarComidaConEsaComida() {
        val abiertas = mutableListOf<String>()
        mostrar(conComidas, onCambiar = { abiertas += it })

        rule.onNodeWithContentDescription("Cambiar Almuerzo").performClick()

        assertEquals(listOf("c-2"), abiertas)
    }

    @Test
    fun laPendienteMuestraSusMacrosAsignadosYSusAlimentosConLaCantidad() {
        mostrar(conComidas)

        rule.onAllNodesWithText("Pechuga de pollo · 150 g", useUnmergedTree = true).assertCountEquals(2)
        rule.onAllNodesWithText("Arroz integral · 120 g", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithContentDescription(
            "Almuerzo, pendiente. 446 kilocalorías, 84 de proteínas, 0 de carbohidratos, 10 de grasas. " +
                "Pechuga de pollo, 150 gramos. Arroz integral, 120 gramos.",
        ).assertExists()
    }

    @Test
    fun unaComidaConPorcionesMuestraPorcionesYNoGramos() {
        val banana = alimentoPlanificadoUi(
            "b", "Banana", cantidadCentesimas = 150, porcionDescripcion = "1 unidad", porcionGramosCentesimas = 12_000,
        )
        val unica = alimentoPlanificadoUi(
            "u", "Yogur", cantidadCentesimas = 100, porcionDescripcion = "1 pote", porcionGramosCentesimas = 20_000,
        )
        mostrar(NutricionUiState(plan = dia(comidaUi("c-1", "Merienda", pendienteProxima, alimentos = listOf(banana, unica)))))

        rule.onAllNodesWithText("Banana · 1,5 porciones", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithText("Yogur · 1 porción", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun laRegistradaOcupaUnaFilaConElChipYLasKcalConsumidas() {
        mostrar(conComidas)

        rule.onNodeWithText("Registrada").assertIsDisplayed()
        rule.onNodeWithText("420 kcal").assertIsDisplayed()
        rule.onNodeWithText("Desayuno").assertIsDisplayed()
        // Las pendientes no son clickeables en el cuerpo: se registra con un botón explícito.
        rule.onNodeWithContentDescription("Almuerzo, pendiente", substring = true).assertExists()
    }

    @Test
    fun unaComidaLibreRegistradaDiceSinMacrosYNuncaUnCero() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi("c-1", "Merienda", registradaUi("c-1", "Merienda", ModalidadDeComida.LIBRE)),
                    consumido = Macros.CERO,
                    libres = 1,
                ),
            ),
        )

        rule.onNodeWithText("Libre").assertIsDisplayed()
        rule.onNodeWithText("Sin macros").assertIsDisplayed()
        rule.onNodeWithText("0 kcal").assertDoesNotExist()
        rule.onNodeWithText("P 0", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Merienda, libre, sin macros.").assertExists()
    }

    @Test
    fun conTodoRegistradoLoDiceArribaDeLaLista() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi("c-1", "Desayuno", registradaUi("c-1", "Desayuno")),
                    comidaUi("c-2", "Almuerzo", registradaUi("c-2", "Almuerzo")),
                ),
            ),
        )

        rule.onNodeWithText("Registraste todas las comidas de hoy.").assertIsDisplayed()
        rule.onNodeWithText("Comí lo asignado").assertDoesNotExist()
    }

    @Test
    fun tocarUnaRegistradaAbreElDetalleDeSoloLecturaYSeCierra() {
        mostrar(conComidas)

        rule.onNodeWithContentDescription("Desayuno, registrada. 420 kilocalorías.").performClick()

        rule.onNode(isDialog()).assertIsDisplayed()
        rule.onNodeWithText("Como lo asignado").assertIsDisplayed()
        rule.onNodeWithText("Pechuga de pollo · 150 g · 248 kcal").assertIsDisplayed()
        rule.onNodeWithText("Total: 420 kcal · P 38 · C 55 · G 14").assertIsDisplayed()
        rule.onNodeWithText("Cerrar").performClick()
        rule.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun elDetalleDeUnReemplazadoListaLoQueSeRegistro() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi(
                        "c-1", "Almuerzo",
                        registradaUi(
                            "c-1", "Almuerzo", ModalidadDeComida.REEMPLAZADO, consumido = Macros(41_900, 2_810, 4_380, 1_680),
                            alimentos = listOf(
                                AlimentoRegistrado("Milanesa", "100 g", 10_000, 150, Macros(33_000, 2_700, 2_100, 1_650)),
                                AlimentoRegistrado("Banana", "1 unidad", 12_000, 100, Macros(8_900, 110, 2_280, 30)),
                            ),
                        ),
                    ),
                    consumido = Macros(41_900, 2_810, 4_380, 1_680),
                ),
            ),
        )

        rule.onNodeWithContentDescription("Almuerzo, registrada. 419 kilocalorías.").performClick()

        rule.onNodeWithText("Milanesa · 150 g · 330 kcal").assertIsDisplayed()
        rule.onNodeWithText("Banana · 1 porción · 89 kcal").assertIsDisplayed()
    }

    @Test
    fun elDetalleDeUnaLibreMuestraLoQueEscribioYSinMacros() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi("c-1", "Merienda", registradaUi("c-1", "Merienda", ModalidadDeComida.LIBRE)),
                    consumido = Macros.CERO,
                    libres = 1,
                ),
            ),
        )

        rule.onNodeWithContentDescription("Merienda, libre, sin macros.").performClick()

        rule.onNodeWithText("Comida libre").assertIsDisplayed()
        rule.onNodeWithText("Dos empanadas").assertIsDisplayed()
        rule.onNodeWithText("Total: Sin macros").assertIsDisplayed()
    }

    // endregion

    // region Sincronización

    @Test
    fun unaComidaPendienteDeEnvioTerminaEnSinEnviar() {
        mostrar(
            NutricionUiState(
                plan = dia(comidaUi("c-1", "Desayuno", registradaUi("c-1", "Desayuno", marca = MarcaDeEnvio.SIN_ENVIAR))),
            ),
        )

        rule.onNodeWithText("420 kcal · Sin enviar").assertIsDisplayed()
        rule.onNodeWithContentDescription("Desayuno, registrada. 420 kilocalorías, sin enviar.").assertExists()
    }

    @Test
    fun unaComidaRechazadaDiceNoSePudoEnviarYElBannerNoTieneBotones() {
        mostrar(
            conComidas.copy(
                plan = dia(
                    comidaUi("c-1", "Desayuno", registradaUi("c-1", "Desayuno", marca = MarcaDeEnvio.NO_SE_PUDO_ENVIAR)),
                ),
                comidasRechazadas = 2,
            ),
        )

        rule.onNodeWithText("420 kcal · No se pudo enviar").assertIsDisplayed()
        val banner = rule.onNode(hasText("2 comidas no se pudieron enviar", substring = true))
        banner.assertIsDisplayed()
        assertFalse(banner.fetchSemanticsNode().config.contains(SemanticsActions.OnClick))
        listOf("Reintentar", "Descartar", "Entendido").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun unaSolaRechazadaUsaElSingular() {
        mostrar(conComidas.copy(comidasRechazadas = 1))

        rule.onNodeWithText(
            "1 comida no se pudo enviar. Quedó guardada en tu celular, pero tu coach no la va a ver.",
        ).assertIsDisplayed()
    }

    @Test
    fun sinRechazadasNoHayBanner() {
        mostrar(conComidas)

        rule.onNodeWithText("no se pudo enviar", substring = true).assertDoesNotExist()
    }

    // endregion

    // region Barra inferior

    @Test
    fun laBarraTieneCincoPestanasYNutricionEstaSeleccionada() {
        var hoy = 0
        var entrenar = 0
        mostrar(conComidas, onIrAHoy = { hoy++ }, onIrAEntrenar = { entrenar++ })

        rule.onNodeWithContentDescription("Nutrición, pestaña 3 de 5").assertIsSelected()
        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 5").assertAreaTactilDe48dp().performClick()
        rule.onNodeWithContentDescription("Entrenar, pestaña 2 de 5").performClick()

        assertEquals(1, hoy)
        assertEquals(1, entrenar)
    }

    // endregion

    // region Fuente grande

    @Test
    fun conFuenteGrandeLaProximaComidaVaAntesQueLaComparativa() {
        mostrar(conComidas, fontScale = 2f, anchoDp = 320)

        val proxima = rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo").getUnclippedBoundsInRoot().top
        val comparativa = rule.onNodeWithText("Te faltan 860 kcal").getUnclippedBoundsInRoot().top

        assertTrue("La próxima comida ($proxima) tiene que ir antes que la comparativa ($comparativa)", proxima < comparativa)
    }

    @Test
    fun conFuenteNormalLaComparativaSigueAntesQueLaProximaComida() {
        mostrar(conComidas)

        val proxima = rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo").getUnclippedBoundsInRoot().top
        val comparativa = rule.onNodeWithText("Te faltan 860 kcal").getUnclippedBoundsInRoot().top

        assertTrue(comparativa < proxima)
    }

    @Test
    fun conFuenteAl200ALaEtiquetaDeNutricionDeLaBarraNoSeLeCortaElNombre() {
        mostrar(conComidas, fontScale = 2f, anchoDp = 320)

        val resultados = mutableListOf<TextLayoutResult>()
        rule.onAllNodesWithText("Nutrición", useUnmergedTree = true).onLast()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(resultados) }

        assertFalse("La etiqueta quedó cortada", resultados.single().hasVisualOverflow)
    }

    @Test
    fun elDetalleDiceSinMacrosDeUnAlimentoRegistradoSinMacrosYNuncaCero() {
        mostrar(
            NutricionUiState(
                plan = dia(
                    comidaUi(
                        "c-1", "Almuerzo",
                        registradaUi(
                            "c-1", "Almuerzo", ModalidadDeComida.EDITADO,
                            alimentos = listOf(AlimentoRegistrado("Milanesa", "100 g", 10_000, 150, null)),
                        ),
                    ),
                ),
            ),
        )

        rule.onNodeWithContentDescription("Almuerzo, registrada. 420 kilocalorías.").performClick()

        rule.onNodeWithText("Milanesa · 150 g · Sin macros").assertIsDisplayed()
        rule.onNodeWithText("Milanesa · 150 g · 0 kcal").assertDoesNotExist()
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpTodoSeAlcanzaYNingunBotonQuedaCortado() {
        mostrar(conComidas, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText(disclaimer).assertIsDisplayed()
        rule.onNodeWithText("Te faltan 860 kcal").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Comí lo asignado en Almuerzo").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        rule.onNodeWithContentDescription("Cambiar Almuerzo").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Comí lo asignado en Merienda").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Cambiar Merienda").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
    }

    @Test
    fun conFuenteAl200LosMacrosDeLaComparativaSiguenLegibles() {
        mostrar(conComidas, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("82 de 150 g").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Carbohidratos").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("140 de 230 g").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200SinPlanElBotonSigueAlAlcance() {
        mostrar(NutricionUiState(plan = EstadoDelPlan.SinPlan), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Volver a revisar").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp)
    }

    // endregion
}
