package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.entrenamiento.domain.ObjetivoDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Registrar serie: valores precargados, validación, RIR, "Guardar serie" y su área táctil (spec §6). */
@RunWith(AndroidJUnit4::class)
class RegistrarSerieContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val precargada = RegistrarSerieUiState.Contenido(
        ejercicioNombre = "Press de banca plano con barra",
        numeroDeSerie = 3,
        objetivo = ObjetivoDeEjercicio(series = 4, repeticionesMin = 8, repeticionesMax = 12),
        ultimaVez = UltimaVezDeEjercicio(6_000, 10),
        nota = "Pausa de un segundo abajo",
        pideRir = true,
        pesoTexto = "62,5",
        repeticionesTexto = "9",
        rir = 2,
        enfocarPeso = false,
    )

    private class Llamados {
        val peso = mutableListOf<String>()
        val pasosDePeso = mutableListOf<Int>()
        val repeticiones = mutableListOf<String>()
        val pasosDeRepeticiones = mutableListOf<Int>()
        val rir = mutableListOf<Int>()
        var guardar = 0
        var cerrar = 0
        var volverAHoy = 0
    }

    private val llamados = Llamados()

    private fun mostrar(state: RegistrarSerieUiState, fontScale: Float = 1f, anchoDp: Int? = null) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        RegistrarSerieContent(
                            state = state,
                            onCerrar = { llamados.cerrar++ },
                            onVolverAHoy = { llamados.volverAHoy++ },
                            onPesoChange = { llamados.peso += it },
                            onPesoPaso = { llamados.pasosDePeso += it },
                            onRepeticionesChange = { llamados.repeticiones += it },
                            onRepeticionesPaso = { llamados.pasosDeRepeticiones += it },
                            onRirChange = { llamados.rir += it },
                            onGuardar = { llamados.guardar++ },
                        )
                    }
                }
            }
        }
    }

    private val camposDeTexto get() = rule.onAllNodes(hasSetTextAction())

    @Test
    fun muestraElContextoDeLaSerie() {
        mostrar(precargada)

        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("Serie 3 de 4").assertIsDisplayed()
        rule.onNodeWithText("Objetivo: 8-12 repeticiones").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 60 kg × 10").assertIsDisplayed()
        rule.onNodeWithText("Nota: Pausa de un segundo abajo").assertIsDisplayed()
    }

    @Test
    fun sinHistorialDiceQueTodaviaNoLoHizo() {
        mostrar(precargada.copy(ultimaVez = null, nota = null))

        rule.onNodeWithText("Todavía no lo hiciste").assertIsDisplayed()
        rule.onNodeWithText("Nota:", substring = true).assertDoesNotExist()
    }

    @Test
    fun conRepeticionesFijasElObjetivoNoMuestraUnRango() {
        mostrar(precargada.copy(objetivo = ObjetivoDeEjercicio(series = 4, repeticionesMin = 10, repeticionesMax = 10)))

        rule.onNodeWithText("Objetivo: 10 repeticiones").assertIsDisplayed()
    }

    @Test
    fun conTodasLasSeriesHechasLaProximaEsExtra() {
        mostrar(precargada.copy(numeroDeSerie = 5))

        rule.onNodeWithText("Serie 5 (extra)").assertIsDisplayed()
        rule.onNodeWithText("Serie 5 de 4").assertDoesNotExist()
    }

    @Test
    fun losValoresPrecargadosSeVenEnLosCamposYGuardarEstaHabilitado() {
        mostrar(precargada)

        camposDeTexto.assertCountEquals(2)
        rule.onAllNodes(hasSetTextAction() and hasText("62,5")).assertCountEquals(1)
        rule.onAllNodes(hasSetTextAction() and hasText("9")).assertCountEquals(1)
        rule.onNodeWithText("Guardar serie").assertIsEnabled()
        rule.onNodeWithText("Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0.").assertDoesNotExist()
    }

    @Test
    fun guardarSerieEsUnBotonDe56DpAAnchoCompletoEnLaMitadInferiorQueLlamaAGuardar() {
        mostrar(precargada)

        val boton = rule.onNodeWithText("Guardar serie").assertHeightIsAtLeast(56.dp)
        val limites = boton.getUnclippedBoundsInRoot()
        val pantalla = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("el botón está en la mitad inferior", limites.top > pantalla.height / 2)
        assertTrue("el botón ocupa el ancho", limites.width >= pantalla.width - 48.dp)

        rule.onNodeWithContentDescription("Guardar serie 3 de Press de banca plano con barra").performClick()
        assertEquals(1, llamados.guardar)
    }

    @Test
    fun sinPesoElCampoTomaElFocoElBotonEstaDeshabilitadoYLaAyudaExplicaPorQue() {
        mostrar(precargada.copy(pesoTexto = "", enfocarPeso = true, pideRir = false, rir = null))
        rule.waitForIdle()

        camposDeTexto[0].assertIsFocused()
        // Con el teclado abierto el botón del pie sigue a la vista: la pantalla se achica en vez de taparlo.
        rule.onNodeWithText("Guardar serie").assertIsDisplayed().assertIsNotEnabled()
        rule.onNodeWithText("Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0.").assertIsDisplayed()
        // Vacío no es cero: ni el campo ni el stepper muestran un 0.
        rule.onNodeWithText("0").assertDoesNotExist()
        rule.onNodeWithText("—", substring = true).assertIsDisplayed()
    }

    @Test
    fun elBotonDeshabilitadoExplicaElMotivoParaTalkBack() {
        mostrar(precargada.copy(pesoTexto = ""))

        rule.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0.",
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun conUnPesoFueraDeRangoElCampoMuestraElErrorYGuardarSeDeshabilita() {
        mostrar(precargada.copy(pesoTexto = "1000"))

        rule.onNodeWithText("Ingresá un peso de 0 a 999,99 kg, con hasta 2 decimales.").assertIsDisplayed()
        rule.onNodeWithText("Guardar serie").assertIsNotEnabled()
    }

    @Test
    fun conRepeticionesInvalidasElCampoMuestraElErrorYGuardarSeDeshabilita() {
        mostrar(precargada.copy(repeticionesTexto = "0"))

        rule.onNodeWithText("Ingresá entre 1 y 100 repeticiones.").assertIsDisplayed()
        rule.onNodeWithText("Guardar serie").assertIsNotEnabled()
    }

    @Test
    fun alTipearElPesoOLasRepeticionesSeAvisaConElTextoCompleto() {
        mostrar(precargada)

        camposDeTexto[0].performTextReplacement("70")
        camposDeTexto[1].performTextReplacement("11")

        assertEquals(listOf("70"), llamados.peso)
        assertEquals(listOf("11"), llamados.repeticiones)
    }

    @Test
    fun losSteppersDePesoAvanzanDe250EnCentesimasYLosDeRepeticionesDeA1() {
        mostrar(precargada)

        rule.onNodeWithContentDescription("Sumar 2,5 kilos").performScrollTo().assertAreaTactilDe48dp().performClick()
        rule.onNodeWithContentDescription("Restar 2,5 kilos").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Sumar 1 repetición").performScrollTo().assertAreaTactilDe48dp().performClick()
        rule.onNodeWithContentDescription("Restar 1 repetición").performScrollTo().performClick()

        assertEquals(listOf(6_500, 6_000), llamados.pasosDePeso)
        assertEquals(listOf(10, 8), llamados.pasosDeRepeticiones)
    }

    @Test
    fun losSteppersDicenSuValorParaTalkBack() {
        mostrar(precargada)

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "62,5 kilos"),
        ).assertExists()
        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "9 repeticiones"),
        ).assertExists()
    }

    @Test
    fun elRirApareceSoloSiElEjercicioLoPideConSeisOpcionesYUnaElegida() {
        mostrar(precargada)

        rule.onNodeWithText("Repeticiones que te quedaron antes de llegar al fallo.").performScrollTo().assertIsDisplayed()
        (0..5).forEach { valor -> rule.onNodeWithContentDescription("RIR $valor").performScrollTo().assertAreaTactilDe48dp() }
        rule.onNodeWithContentDescription("RIR 2").assertIsSelected()
        rule.onNodeWithContentDescription("RIR 3").assertIsNotSelected()
    }

    @Test
    fun sinRirElEjercicioNoMuestraElSelector() {
        mostrar(precargada.copy(pideRir = false, rir = null))

        rule.onNodeWithContentDescription("RIR 2").assertDoesNotExist()
        rule.onNodeWithText("Repeticiones que te quedaron antes de llegar al fallo.").assertDoesNotExist()
    }

    @Test
    fun elegirUnRirLoAvisa() {
        mostrar(precargada.copy(rir = null))

        rule.onNodeWithContentDescription("RIR 4").performScrollTo().performClick()

        assertEquals(listOf(4), llamados.rir)
    }

    @Test
    fun sinRirElegidoSePuedeGuardar() {
        mostrar(precargada.copy(rir = null))

        rule.onNodeWithText("Guardar serie").assertIsEnabled().performClick()

        assertEquals(1, llamados.guardar)
    }

    @Test
    fun siNoSePudoGuardarMuestraElBannerYConservaLosValores() {
        mostrar(precargada.copy(errorAlGuardar = true))

        rule.onNodeWithText("No pudimos guardar la serie en tu celular. Probá de nuevo.").assertIsDisplayed()
        rule.onAllNodes(hasSetTextAction() and hasText("62,5")).assertCountEquals(1)
        rule.onNodeWithText("Guardar serie").assertIsEnabled()
    }

    @Test
    fun mientrasSeGuardaElBotonNoSePuedeVolverATocar() {
        mostrar(precargada.copy(guardando = true))

        rule.onNodeWithText("Guardar serie").assertIsNotEnabled()
    }

    @Test
    fun laXCierraSinGuardarYTieneNombreAccesible() {
        mostrar(precargada)

        rule.onNodeWithContentDescription("Cerrar sin guardar").assertAreaTactilDe48dp().performClick()

        assertEquals(1, llamados.cerrar)
        assertEquals(0, llamados.guardar)
    }

    @Test
    fun siNoSePuedeAbrirOfreceVolverAHoy() {
        mostrar(RegistrarSerieUiState.NoDisponible)

        rule.onNodeWithText("No pudimos abrir este entrenamiento").assertIsDisplayed()
        rule.onNodeWithText("Volver a Hoy").performClick()

        assertEquals(1, llamados.volverAHoy)
    }

    @Test
    fun mientrasCargaNoSeDibujaNada() {
        mostrar(RegistrarSerieUiState.Cargando)

        rule.onNodeWithText("Guardar serie").assertDoesNotExist()
        rule.onAllNodesWithText("Serie", substring = true).assertCountEquals(0)
    }

    @Test
    fun conFuenteGrandeElNombreDelEjercicioSeRepiteCompletoEnElFormularioYSoloUnoSeLee() {
        mostrar(precargada, fontScale = 2f, anchoDp = 320)

        // Barra superior y copia del formulario; la copia queda fuera de TalkBack.
        rule.onAllNodesWithText("Press de banca plano con barra", useUnmergedTree = true).assertCountEquals(2)
        rule.onNode(
            hasText("Press de banca plano con barra") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.InvisibleToUser),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun conFuenteNormalElNombreDelEjercicioNoSeRepite() {
        mostrar(precargada)

        rule.onAllNodesWithText("Press de banca plano con barra", useUnmergedTree = true).assertCountEquals(1)
    }

    private fun verificarPesoLargoAl200ALos320Dp(peso: String) {
        mostrar(precargada.copy(pesoTexto = peso), fontScale = 2f, anchoDp = 320)

        rule.onAllNodes(hasSetTextAction() and hasText(peso)).assertCountEquals(1)
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$peso kilos"))
            .performScrollTo()
            .assertIsDisplayed()
        // El valor entra en una línea, sin cortarse, tanto en el campo como en el stepper.
        val disposiciones = rule.onAllNodesWithText(peso, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { nodo ->
            nodo.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { accion ->
                mutableListOf<TextLayoutResult>().takeIf { accion(it) }?.firstOrNull()
            }
        }
        assertTrue("no se pudo leer el texto de $peso", disposiciones.isNotEmpty())
        disposiciones.forEach {
            assertEquals("$peso en una sola línea", 1, it.lineCount)
            assertFalse("$peso se corta", it.didOverflowWidth)
        }
        // Con fuente grande el stepper de peso no lleva "kg": la etiqueta del campo ya lo dice.
        rule.onAllNodesWithText("kg").assertCountEquals(1)
        rule.onNodeWithContentDescription("Sumar 2,5 kilos").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Restar 2,5 kilos").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithText("Guardar serie").assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ALos320DpUnPesoDeCuatroCaracteresSeMuestraCompletoYLosBotonesSiguenAlAlcance() {
        verificarPesoLargoAl200ALos320Dp("142,5")
    }

    @Test
    fun conFuenteAl200ALos320DpUnPesoDeSeisCaracteresSeMuestraCompletoYLosBotonesSiguenAlAlcance() {
        verificarPesoLargoAl200ALos320Dp("999,99")
    }

    @Test
    fun conFuenteNormalElStepperDePesoSigueMostrandoLaUnidad() {
        mostrar(precargada)

        rule.onAllNodesWithText("kg").assertCountEquals(2)
    }

    @Test
    fun elCampoDePesoSeAnunciaComoPesoEnKilosYSigueLeyendoSuValor() {
        mostrar(precargada)

        rule.onNodeWithContentDescription("Peso en kilos").assertExists()
        rule.onAllNodes(hasSetTextAction() and hasText("62,5") and hasContentDescription("Peso en kilos"))
            .assertCountEquals(1)
        // La etiqueta visible no se lee aparte.
        rule.onNodeWithText("Peso (kg)").assertDoesNotExist()
    }

    @Test
    fun cadaChipDeRirDicePosicionDentroDeLosSeis() {
        mostrar(precargada)

        rule.onNode(
            SemanticsMatcher("grupo de 6") { it.config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount == 6 },
        ).assertExists()
        (0..5).forEach { valor ->
            rule.onNodeWithContentDescription("RIR $valor").assertExists().also { nodo ->
                val info = nodo.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionItemInfo)
                assertEquals("posición de RIR $valor", valor, info?.rowIndex)
            }
        }
    }

    @Test
    fun conRepeticionesVaciasElStepperDiceSinRepeticionesYElMasCargaElMinimoDelRango() {
        mostrar(precargada.copy(repeticionesTexto = ""))

        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sin repeticiones"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithContentDescription("Restar 1 repetición").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Sumar 1 repetición").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(8), llamados.pasosDeRepeticiones)
    }

    @Test
    fun conPesoVacioElMenosQuedaDeshabilitadoYElMasCargaElPrimerPaso() {
        mostrar(precargada.copy(pesoTexto = "", enfocarPeso = false))

        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sin peso"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithContentDescription("Restar 2,5 kilos").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Sumar 2,5 kilos").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(250), llamados.pasosDePeso)
    }
    @Test
    fun conFuenteAl200ACientoVeinteDpElBotonSigueVisibleYLosSeisRirAlcanzables() {
        mostrar(precargada, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Guardar serie").assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        (0..5).forEach { valor -> rule.onNodeWithContentDescription("RIR $valor").performScrollTo().assertIsDisplayed() }
        rule.onNodeWithContentDescription("Sumar 2,5 kilos").performScrollTo().assertIsDisplayed()
    }

    // Reemplazo y extra (spec 13.4 y 13.7)

    private val reemplazo = precargada.copy(
        ejercicioNombre = "Fondos en banco",
        origen = OrigenDeEjercicio.REEMPLAZO,
        reemplazaA = "Press de banca plano con barra",
        numeroDeSerie = 1,
        nota = null,
    )

    private val extraSinHistorial = precargada.copy(
        ejercicioNombre = "Face pull",
        origen = OrigenDeEjercicio.EXTRA,
        objetivo = null,
        numeroDeSerie = 1,
        ultimaVez = null,
        nota = null,
        pideRir = false,
        pesoTexto = "",
        repeticionesTexto = "",
        rir = null,
        enfocarPeso = true,
    )

    @Test
    fun unReemplazoMuestraSuObjetivoHeredadoAQuienReemplazaYNiNotaNiCarga() {
        mostrar(reemplazo)

        rule.onNodeWithText("Serie 1 de 4").assertIsDisplayed()
        rule.onNodeWithText("Objetivo: 8-12 repeticiones").assertIsDisplayed()
        rule.onNodeWithText("Reemplaza a Press de banca plano con barra solo en este entrenamiento.").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 60 kg × 10").assertIsDisplayed()
        rule.onNodeWithText("Nota:", substring = true).assertDoesNotExist()
        // Hereda lo que el planificado pedía: el RIR sigue disponible.
        rule.onNodeWithContentDescription("RIR 2").performScrollTo().assertExists()
    }

    @Test
    fun unExtraNoTieneObjetivoNiSerieDeNDiceQueNoCambiaLaRutinaYNoPideRir() {
        mostrar(extraSinHistorial.copy(ultimaVez = UltimaVezDeEjercicio(1_500, 12)))

        rule.onNodeWithText("Serie 1 (extra)").assertIsDisplayed()
        rule.onNodeWithText("Ejercicio extra. No cambia tu rutina.").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 15 kg × 12").assertIsDisplayed()
        rule.onNodeWithText("Objetivo:", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Reemplaza a", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("RIR 2").assertDoesNotExist()
    }

    @Test
    fun unExtraSinHistorialArrancaConPesoYRepeticionesVaciosYGuardarSeHabilitaAlCargarAmbos() {
        mostrar(extraSinHistorial)
        rule.waitForIdle()

        camposDeTexto[0].assertIsFocused()
        rule.onNodeWithText("Todavía no lo hiciste").assertIsDisplayed()
        rule.onNodeWithText("Guardar serie").assertIsNotEnabled()
        rule.onNodeWithText("Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0.").assertIsDisplayed()
        // Sin repeticiones todavía no se las pide: la ayuda aparece cuando el peso ya está.
        rule.onNodeWithText("Cargá las repeticiones para guardar.").assertDoesNotExist()
        rule.onNodeWithText("Ingresá entre 1 y 100 repeticiones.").assertDoesNotExist()
    }

    @Test
    fun conElPesoCargadoYSinRepeticionesLaAyudaPideLasRepeticionesYElMasCargaUno() {
        mostrar(extraSinHistorial.copy(pesoTexto = "40", enfocarPeso = false))

        rule.onNodeWithText("Guardar serie").assertIsNotEnabled()
        // La ayuda está en el campo y en el estado del botón, que TalkBack lee.
        rule.onNodeWithText("Cargá las repeticiones para guardar.").performScrollTo().assertIsDisplayed()
        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Cargá las repeticiones para guardar."),
        ).assertExists()
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sin repeticiones"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithContentDescription("Sumar 1 repetición").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(1), llamados.pasosDeRepeticiones)
    }
}
