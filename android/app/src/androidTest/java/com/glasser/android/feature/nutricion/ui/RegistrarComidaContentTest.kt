package com.glasser.android.feature.nutricion.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.testutil.alimentoPlanificadoUi
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Registrar comida: alimentos con su cantidad, "Libre", el pie con el total y "Guardar comida", los estados y la
 * confirmación al salir con cambios sin guardar.
 */
@RunWith(AndroidJUnit4::class)
class RegistrarComidaContentTest {

    @get:Rule
    val rule = createComposeRule()

    private class Llamados {
        var atras = 0
        var descartar = 0
        val modos = mutableListOf<Boolean>()
        val textos = mutableListOf<Pair<String, String>>()
        val pasos = mutableListOf<Pair<String, Double>>()
        val quitados = mutableListOf<String>()
        var deshacerQuitar = 0
        val descartados = mutableListOf<String>()
        var volverALoAsignado = 0
        val textosLibres = mutableListOf<String>()
        var seguirEditando = 0
        var guardar = 0
        val cambiados = mutableListOf<String>()
        var agregar = 0
        var avisosMostrados = 0
    }

    private val llamados = Llamados()

    private val pollo = alimentoPlanificadoUi("pollo", "Pechuga de pollo", cantidadCentesimas = 150)
    private val arroz = alimentoPlanificadoUi("arroz", "Arroz integral", cantidadCentesimas = 120)
    private val planificados = listOf(pollo, arroz)

    private val contenido = RegistrarComidaUiState.Contenido(
        comidaId = "c-1",
        comidaNombre = "Almuerzo",
        asignado = CalculoDeMacros.sumar(planificados.map { it.macros }),
        planificados = planificados,
        alimentos = planificados.map(AlimentoEnEdicion::de),
    )

    private val disclaimer = "Los valores son orientativos y no reemplazan la consulta profesional."

    private fun mostrar(
        state: RegistrarComidaUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        snackbarHostState: SnackbarHostState = SnackbarHostState(),
    ) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        RegistrarComidaContent(
                            state = state,
                            snackbarHostState = snackbarHostState,
                            onAtras = { llamados.atras++ },
                            onDescartar = { llamados.descartar++ },
                            onModoChange = { llamados.modos += it },
                            onCantidadChange = { clave, texto -> llamados.textos += clave to texto },
                            onCantidadPaso = { clave, valor -> llamados.pasos += clave to valor },
                            onQuitar = { llamados.quitados += it },
                            onCambiar = { llamados.cambiados += it },
                            onAgregar = { llamados.agregar++ },
                            onAvisoMostrado = { llamados.avisosMostrados++ },
                            onDeshacerQuitar = { llamados.deshacerQuitar++ },
                            onQuitadoDescartado = { llamados.descartados += it },
                            onVolverALoAsignado = { llamados.volverALoAsignado++ },
                            onTextoLibreChange = { llamados.textosLibres += it },
                            onSeguirEditando = { llamados.seguirEditando++ },
                            onGuardar = { llamados.guardar++ },
                        )
                    }
                }
            }
        }
    }

    // region Con alimentos

    @Test
    fun muestraLaComidaConSusAlimentosLoAsignadoYElTotal() {
        mostrar(contenido)

        rule.onNodeWithText("Almuerzo").assertIsDisplayed()
        rule.onNodeWithText("Con alimentos").assertIsDisplayed()
        rule.onNodeWithText("Libre").assertIsDisplayed()
        rule.onNodeWithText("Asignado: 446 kcal · P 84 · C 0 · G 10").assertIsDisplayed()
        rule.onNodeWithText("Pechuga de pollo").assertIsDisplayed()
        rule.onAllNodesWithText("165 kcal por 100 g").assertCountEquals(2)
        rule.onNodeWithText("Esta comida: 446 kcal · P 84 · C 0 · G 10").assertIsDisplayed()
    }

    @Test
    fun elDisclaimerEstaFijoDebajoDeLaBarraYNoScrollea() {
        mostrar(contenido)

        rule.onNodeWithText(disclaimer).assertIsDisplayed()
    }

    @Test
    fun guardarEstaHabilitadoDeEntradaYEsUnSoloToqueDe56Dp() {
        mostrar(contenido)

        rule.onNodeWithText("Guardar comida").assertIsEnabled().assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(1, llamados.guardar)
    }

    @Test
    fun laCantidadSeEditaPorTecladoEnLaUnidadDelAlimento() {
        mostrar(contenido)

        rule.onNodeWithContentDescription("Cantidad de Pechuga de pollo en gramos").performScrollTo().performTextReplacement("180")

        assertEquals(listOf("pollo" to "180"), llamados.textos)
    }

    @Test
    fun elStepperDeGramosSumaYRestaDeADiezYTieneAreaTactilDe48Dp() {
        mostrar(contenido)

        rule.onAllNodesWithContentDescription("Sumar 10 gramos")[0]
            .performScrollTo().assertAreaTactilDe48dp().performClick()
        rule.onAllNodesWithContentDescription("Restar 10 gramos")[0].performScrollTo().assertAreaTactilDe48dp()

        assertEquals(listOf("pollo" to 160.0), llamados.pasos)
    }

    @Test
    fun unAlimentoEnPorcionesSeEditaDeADiezMediasPorciones() {
        val banana = alimentoPlanificadoUi(
            "banana", "Banana", cantidadCentesimas = 200, porcionDescripcion = "1 unidad", porcionGramosCentesimas = 12_000,
        )
        mostrar(
            RegistrarComidaUiState.Contenido(
                comidaId = "c-2",
                comidaNombre = "Merienda",
                asignado = banana.macros,
                planificados = listOf(banana),
                alimentos = listOf(AlimentoEnEdicion.de(banana)),
            ),
        )

        rule.onNodeWithContentDescription("Cantidad de Banana en porciones").performScrollTo().assertExists()
        rule.onNodeWithContentDescription("Sumar 0,5 porciones").performScrollTo().performClick()

        assertEquals(listOf("banana" to 2.5), llamados.pasos)
    }

    @Test
    fun quitarSacaEseAlimentoYTieneContextoParaTalkBack() {
        mostrar(contenido)

        rule.onNodeWithContentDescription("Quitar Arroz integral").performScrollTo().assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("arroz"), llamados.quitados)
    }

    @Test
    fun volverALoAsignadoSoloApareceConCambios() {
        mostrar(contenido)
        rule.onNodeWithText("Volver a lo asignado").assertDoesNotExist()
    }

    @Test
    fun conCambiosApareceVolverALoAsignadoYRestauraDeUnToque() {
        mostrar(contenido.copy(alimentos = listOf(AlimentoEnEdicion(pollo, "200"), AlimentoEnEdicion.de(arroz))))

        rule.onNodeWithText("Volver a lo asignado").performScrollTo().performClick()

        assertEquals(1, llamados.volverALoAsignado)
    }

    @Test
    fun elTotalSigueLaCantidadEditada() {
        mostrar(contenido.copy(alimentos = listOf(AlimentoEnEdicion(pollo, "200"), AlimentoEnEdicion.de(arroz))))

        // 200 g de pollo (330 kcal) + 120 g de arroz (198 kcal).
        rule.onNodeWithText("Esta comida: 528 kcal · P 99 · C 0 · G 12").assertIsDisplayed()
    }

    @Test
    fun sinAlimentosGuardarQuedaDeshabilitadoYDiceComoSeguirSinRojo() {
        mostrar(contenido.copy(alimentos = emptyList()))

        rule.onNodeWithText("Guardar comida").assertIsNotEnabled()
        rule.onNodeWithText("Volvé a lo asignado o registrá una comida libre.").assertIsDisplayed()
        rule.onNodeWithText("Esta comida:", substring = true).assertDoesNotExist()
    }

    @Test
    fun conUnaCantidadInvalidaMarcaElErrorYDeshabilitaGuardar() {
        mostrar(contenido.copy(alimentos = listOf(AlimentoEnEdicion(pollo, "0"), AlimentoEnEdicion.de(arroz))))

        rule.onNodeWithText("Ingresá una cantidad mayor a 0.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Guardar comida").assertIsNotEnabled()
        rule.onNodeWithText("Corregí las cantidades para guardar la comida.").assertIsDisplayed()
    }

    @Test
    fun siFallaAlEscribirDiceQueSePuedeVolverAIntentar() {
        mostrar(contenido.copy(errorAlGuardar = true))

        rule.onNodeWithText("No pudimos guardar la comida. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Guardar comida").assertIsEnabled()
    }

    @Test
    fun mientrasGuardaNoSePuedeVolverATocar() {
        mostrar(contenido.copy(guardando = true))

        rule.onNodeWithText("Guardar comida").assertIsNotEnabled()
    }

    // endregion

    // region Libre

    @Test
    fun elChipLibreCambiaDeModoSinPerderNada() {
        mostrar(contenido)

        rule.onNodeWithText("Con alimentos").assertIsSelected()
        rule.onNodeWithText("Libre").performClick()

        assertEquals(listOf(true), llamados.modos)
    }

    @Test
    fun enModoLibreHayUnCampoConContadorYNoSeMuestranMacros() {
        mostrar(contenido.copy(libre = true))

        rule.onNodeWithText("Libre").assertIsSelected()
        rule.onNodeWithContentDescription("¿Qué comiste?").assertIsDisplayed()
        rule.onNodeWithText("0 / 200").assertIsDisplayed()
        rule.onNodeWithText("Una comida libre queda registrada, pero no suma macros.").assertIsDisplayed()
        rule.onNodeWithText("Esta comida:", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Asignado:", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Pechuga de pollo").assertDoesNotExist()
        rule.onNodeWithText(disclaimer).assertIsDisplayed()
    }

    @Test
    fun libreVaciaNoSePuedeGuardarYExplicaPorQue() {
        mostrar(contenido.copy(libre = true))

        rule.onNodeWithText("Guardar comida").assertIsNotEnabled()
        rule.onNodeWithText("Contanos qué comiste para registrarla.").assertIsDisplayed()
    }

    @Test
    fun libreConTextoSeGuardaYMuestraElContador() {
        mostrar(contenido.copy(libre = true, textoLibre = "Dos empanadas"))

        rule.onNodeWithText("Guardar comida").assertIsEnabled().performClick()
        rule.onNodeWithText("13 / 200").assertIsDisplayed()
        assertEquals(1, llamados.guardar)
    }

    @Test
    fun escribirEnLibreAvisaAlViewModel() {
        mostrar(contenido.copy(libre = true))

        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Pizza")

        assertEquals(listOf("Pizza"), llamados.textosLibres)
    }

    // endregion

    // region Salir

    @Test
    fun laFlechaDeVolverAvisaAlViewModel() {
        mostrar(contenido)

        rule.onNodeWithContentDescription("Volver").assertAreaTactilDe48dp().performClick()

        assertEquals(1, llamados.atras)
    }

    @Test
    fun conCambiosSinGuardarPreguntaAntesDeDescartar() {
        mostrar(contenido.copy(confirmandoSalida = true))

        rule.onNode(isDialog()).assertIsDisplayed()
        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithText("Todavía no guardaste esta comida.").assertIsDisplayed()
        rule.onNodeWithText("Seguir editando").performClick()
        rule.onNodeWithText("Descartar").performClick()

        assertEquals(1, llamados.seguirEditando)
        assertEquals(1, llamados.descartar)
    }

    @Test
    fun sinConfirmacionPendienteNoHayDialogo() {
        mostrar(contenido)

        rule.onNode(isDialog()).assertDoesNotExist()
    }

    // endregion

    // region Quitar con deshacer

    @Test
    fun alQuitarUnAlimentoElAvisoOfreceDeshacer() {
        val snackbar = SnackbarHostState()
        mostrar(
            contenido.copy(
                alimentos = listOf(AlimentoEnEdicion.de(arroz)),
                quitado = AlimentoQuitado(AlimentoEnEdicion.de(pollo), posicion = 0),
            ),
            snackbarHostState = snackbar,
        )

        rule.onNodeWithText("Quitaste Pechuga de pollo").assertIsDisplayed()
        rule.onNodeWithText("Deshacer").assertAreaTactilDe48dp().performClick()
        rule.waitForIdle()

        assertEquals(1, llamados.deshacerQuitar)
    }

    // endregion

    // region No disponible y fuente grande

    @Test
    fun siLaComidaYaNoEstaEnElPlanOfreceVolver() {
        mostrar(RegistrarComidaUiState.NoDisponible)

        rule.onNodeWithText("No encontramos esta comida").assertIsDisplayed()
        rule.onNodeWithText("Volver a Nutrición").performClick()

        assertEquals(1, llamados.descartar)
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpNadaSeCortaYElBotonDeGuardarSeAlcanza() {
        mostrar(contenido.copy(alimentos = listOf(AlimentoEnEdicion(pollo, "200"), AlimentoEnEdicion.de(arroz))), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Guardar comida").assertIsDisplayed().assertHeightIsAtLeast(56.dp).assertIsEnabled()
        rule.onNodeWithText("Con alimentos").assertIsDisplayed()
        rule.onNodeWithText("Libre").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Sumar 10 gramos")[0].performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Quitar Pechuga de pollo").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithText("Volver a lo asignado").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(disclaimer).assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ElModoLibreSigueUsable() {
        mostrar(contenido.copy(libre = true, textoLibre = "Dos empanadas y una gaseosa"), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Guardar comida").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithText("27 / 200").performScrollTo().assertIsDisplayed()
    }

    // endregion


    // region Cambiar y agregar alimentos (12b-3)

    @Test
    fun cambiarYAgregarUnAlimentoAbrenLaBusqueda() {
        mostrar(contenido)

        rule.onNodeWithContentDescription("Cambiar Arroz integral").performScrollTo().assertAreaTactilDe48dp().performClick()
        rule.onNodeWithText("Agregar un alimento").performScrollTo().assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("arroz"), llamados.cambiados)
        assertEquals(1, llamados.agregar)
    }

    @Test
    fun conUnAlimentoReemplazadoMuestraSuNombreSusMacrosYElTotalDeLaComida() {
        val milanesa = com.glasser.android.testutil.alimentoPlanificadoUi("nuevo-milanesa", "Milanesa", cantidadCentesimas = 150)
        val reemplazado = contenido.copy(
            alimentos = listOf(AlimentoEnEdicion.de(milanesa), AlimentoEnEdicion.de(arroz)),
            aviso = AvisoDeAlimento.Cambiado("Pechuga de pollo", "Milanesa"),
        )
        val snackbar = SnackbarHostState()
        mostrar(reemplazado, snackbarHostState = snackbar)

        rule.onNodeWithText("Milanesa").assertIsDisplayed()
        rule.onNodeWithText("Volver a lo asignado").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cambiaste Pechuga de pollo por Milanesa").assertIsDisplayed()
        rule.waitUntil(6_000) { llamados.avisosMostrados > 0 }
    }

    // endregion

    @Test
    fun conFuenteAl200ElDisclaimerSigueFijoArriba() {
        mostrar(contenido, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText(disclaimer).assertIsDisplayed()
    }
}
