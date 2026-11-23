package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Entrenar: los días de la rutina con sus ejercicios, "Empezá" por día con la regla de la sesión en curso, y los
 * estados sin rutina.
 */
@RunWith(AndroidJUnit4::class)
class EntrenarContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val conRutina = InicioAlumnoUiState(
        nombre = "Tomás",
        rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
    )

    private val enCurso = EntrenamientoEnCurso(
        id = "e-1",
        versionRutina = 1,
        posicionDelDia = 0,
        nombreDelDia = "Pecho y tríceps",
        seriesHechas = 2,
        seriesTotales = 12,
        horaDeInicio = LocalTime.of(18, 32),
    )

    private val noDisponible = SemanticsMatcher.expectValue(
        SemanticsProperties.StateDescription,
        "No disponible: tenés un entrenamiento en curso",
    )

    private fun mostrar(
        state: InicioAlumnoUiState,
        onIrAHoy: () -> Unit = {},
        onIrANutricion: () -> Unit = {},
        onEmpezar: (String) -> Unit = {},
        onContinuar: (String) -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                EntrenarContent(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    onIrAHoy = onIrAHoy,
                    onIrANutricion = onIrANutricion,
                    onIrAProgreso = {},
                    onIrAPerfil = {},
                    onEmpezar = onEmpezar,
                    onContinuar = onContinuar,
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
    fun cadaDiaTieneSuBotonEmpezaDe48DpOMasYElDeAfueraNoDiceContinuar() {
        mostrar(conRutina)

        rule.onAllNodesWithText("Empezá").assertCountEquals(2)
        rule.onNodeWithText("Continuar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").assertIsEnabled().assertAreaTactilDe48dp()
        rule.onNodeWithText("Terminá o finalizá tu entrenamiento en curso para empezar otro.").assertDoesNotExist()
        rule.onAllNodesWithText("En curso").assertCountEquals(0)
    }

    @Test
    fun elDiaQueTocaTieneUnBotonPrincipalDe56DpAAnchoCompletoYLosDemasUnoCompacto() {
        mostrar(conRutina)

        val principal = rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").assertHeightIsAtLeast(56.dp)
        assertTrue("el botón del día que toca ocupa el ancho de la tarjeta", principal.ocupaElAncho())

        val compacto = rule.onNodeWithContentDescription("Empezá el Día 2").performScrollTo().assertAreaTactilDe48dp()
        assertTrue("los demás días llevan el botón compacto", !compacto.ocupaElAncho())
    }

    @Test
    fun elDiaEnCursoTieneContinuarComoBotonPrincipalYElQueTocaQuedaCompactoYDeshabilitado() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(posicionDelDia = 1)))

        val principal = rule.onNodeWithContentDescription("Continuar el Día 2").performScrollTo()
            .assertIsEnabled()
            .assertHeightIsAtLeast(56.dp)
        assertTrue("Continuar ocupa el ancho de la tarjeta", principal.ocupaElAncho())

        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").assertIsNotEnabled()
            .also { assertTrue("el día bloqueado no es el principal", !it.ocupaElAncho()) }
    }

    private fun SemanticsNodeInteraction.ocupaElAncho(): Boolean =
        getUnclippedBoundsInRoot().width >= rule.onRoot().getUnclippedBoundsInRoot().width - 96.dp

    @Test
    fun empezaLlamaConElIdDelDiaElegido() {
        val llamados = mutableListOf<String>()
        mostrar(conRutina, onEmpezar = { llamados += it })

        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").performClick()
        rule.onNodeWithContentDescription("Empezá el Día 2").performScrollTo().performClick()

        assertEquals(listOf("dia-1", "dia-2"), llamados)
    }

    @Test
    fun tocarElCuerpoDeUnaTarjetaNoEmpiezaNada() {
        val llamados = mutableListOf<String>()
        mostrar(conRutina, onEmpezar = { llamados += it }, onContinuar = { llamados += it })

        rule.onNodeWithText("Press de banca plano con barra").performClick()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").performClick()
        rule.onNodeWithText("4 ejercicios").performClick()

        assertTrue(llamados.isEmpty())
    }

    @Test
    fun mientrasSeCreaLaSesionLosEmpezaNoSePuedenVolverATocar() {
        mostrar(conRutina.copy(empezando = true))

        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Empezá el Día 2").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun conUnaSesionEnCursoSoloSeMarcaYSeContinuaEsaYLosDemasEmpezaQuedanDeshabilitados() {
        val continuados = mutableListOf<String>()
        val empezados = mutableListOf<String>()
        mostrar(
            conRutina.copy(entrenamiento = enCurso),
            onContinuar = { continuados += it },
            onEmpezar = { empezados += it },
        )

        rule.onNodeWithText("Terminá o finalizá tu entrenamiento en curso para empezar otro.").assertIsDisplayed()
        rule.onAllNodesWithText("En curso").assertCountEquals(1)
        rule.onNodeWithContentDescription("Continuar el Día 1, Pecho y tríceps").assertIsEnabled().performClick()
        rule.onNodeWithContentDescription("Empezá el Día 2").performScrollTo().assertIsNotEnabled().performClick()
        rule.onAllNodes(noDisponible).assertCountEquals(1)

        assertEquals(listOf("e-1"), continuados)
        assertTrue(empezados.isEmpty())
    }

    @Test
    fun elDiaEnCursoSeLeeConSuEstadoParaTalkBack() {
        mostrar(conRutina.copy(entrenamiento = enCurso))

        rule.onNodeWithContentDescription(
            "Día 1, Pecho y tríceps, te toca. 4 ejercicios. " +
                "Press de banca plano con barra, 4 series de 8 a 12 repeticiones, descanso 1 minuto 30 segundos. " +
                "Aperturas con mancuernas, 3 series de 12 repeticiones, descanso 1 minuto. " +
                "Fondos en banco, 3 series de 10 repeticiones, sin descanso. " +
                "Extensión de tríceps en polea, 3 series de 10 a 15 repeticiones, descanso 45 segundos.",
        ).assertIsDisplayed()
    }

    @Test
    fun siLaSesionEsDeOtraVersionNingunDiaSeMarcaYTodosLosEmpezaQuedanDeshabilitadosConElAviso() {
        mostrar(
            conRutina.copy(
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo().copy(version = 2)),
                entrenamiento = enCurso.copy(versionRutina = 1),
            ),
        )

        rule.onNodeWithText("Terminá o finalizá tu entrenamiento en curso para empezar otro.").assertIsDisplayed()
        rule.onAllNodesWithText("En curso").assertCountEquals(0)
        rule.onNodeWithText("Continuar").assertDoesNotExist()
        rule.onAllNodes(noDisponible).assertCountEquals(2)
        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").assertIsNotEnabled()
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

        rule.onNodeWithContentDescription("Entrenar, pestaña 2 de 5").assertIsSelected()
        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 5").performClick()

        assertEquals(1, fueAHoy)
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpElBotonVaEnSuPropiaFilaYSeAlcanza() {
        val llamados = mutableListOf<String>()
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.requiredWidth(320.dp)) {
                        EntrenarContent(
                            state = conRutina.copy(entrenamiento = enCurso),
                            snackbarHostState = SnackbarHostState(),
                            onIrAHoy = {},
                            onIrANutricion = {},
                            onIrAProgreso = {},
                            onIrAPerfil = {},
                            onEmpezar = {},
                            onContinuar = { llamados += it },
                            onReintentar = {},
                        )
                    }
                }
            }
        }

        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("En curso").assertIsDisplayed()
        rule.onNodeWithText("Continuar").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("e-1"), llamados)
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
