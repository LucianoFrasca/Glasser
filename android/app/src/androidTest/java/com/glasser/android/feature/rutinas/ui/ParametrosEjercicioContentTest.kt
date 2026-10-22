package com.glasser.android.feature.rutinas.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantallas D (parámetros) y B (día) del constructor. */
@RunWith(AndroidJUnit4::class)
class ParametrosEjercicioContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val press = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

    private fun mostrar(
        formulario: FormularioEjercicio,
        mostrarDescartar: Boolean = false,
        onSeriesChange: (Int) -> Unit = {},
        onDescansoChange: (Int) -> Unit = {},
        onPideRirChange: (Boolean) -> Unit = {},
        onConfirmar: () -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                ParametrosEjercicioContent(
                    formulario = formulario,
                    mostrarDescartar = mostrarDescartar,
                    onVolver = {},
                    onSeriesChange = onSeriesChange,
                    onRepeticionesChange = {},
                    onDescansoChange = onDescansoChange,
                    onCargaChange = {},
                    onPideRirChange = onPideRirChange,
                    onConfirmar = onConfirmar,
                    onSeguirEditando = {},
                    onDescartar = {},
                )
            }
        }
    }

    @Test
    fun conLosValoresPorDefectoSeAgregaConUnToque() {
        var confirmados = 0
        mostrar(FormularioEjercicio.alta(press), onConfirmar = { confirmados++ })

        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("Pecho").assertIsDisplayed()
        rule.onNodeWithText("1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Agregar al día").assertIsEnabled().performClick()

        assertEquals(1, confirmados)
    }

    @Test
    fun enEdicionElBotonDiceGuardarCambios() {
        mostrar(FormularioEjercicio.edicion(0, BorradorEjercicio(press, 4, 8, 8, 150, 60.0, true)))

        rule.onNodeWithText("Guardar cambios").assertIsDisplayed()
        rule.onNodeWithText("2 min 30 s").assertIsDisplayed()
    }

    @Test
    fun losSteppersPidenUnPasoALaVez() {
        val series = mutableListOf<Int>()
        val descansos = mutableListOf<Int>()
        mostrar(FormularioEjercicio.alta(press), onSeriesChange = { series += it }, onDescansoChange = { descansos += it })

        rule.onNodeWithContentDescription("Sumar 1 serie").performClick()
        rule.onNodeWithContentDescription("Restar 15 segundos").performClick()

        assertEquals(listOf(4), series)
        assertEquals(listOf(75), descansos)
    }

    @Test
    fun elDescansoEnCeroEsSinDescansoYNoSePuedeBajarMas() {
        mostrar(FormularioEjercicio.alta(press).conDescanso(0))

        rule.onNodeWithText("Sin descanso").assertIsDisplayed()
        rule.onNodeWithContentDescription("Restar 15 segundos").assertIsNotEnabled()
    }

    @Test
    fun conLaCargaInvalidaMuestraElErrorYDeshabilitaElBoton() {
        mostrar(FormularioEjercicio.alta(press).conCarga("1000"))

        rule.onNodeWithText("Ingresá un peso mayor a 0 y hasta 500 kg.").assertIsDisplayed()
        rule.onNodeWithText("Agregar al día").assertIsNotEnabled()
    }

    @Test
    fun laCasillaDeRirSeTilda() {
        val valores = mutableListOf<Boolean>()
        mostrar(FormularioEjercicio.alta(press), onPideRirChange = { valores += it })

        rule.onNodeWithText("Que el alumno cargue el RIR").performClick()

        assertEquals(listOf(true), valores)
    }

    @Test
    fun alSalirConCambiosPideConfirmacion() {
        mostrar(FormularioEjercicio.alta(press).conSeries(5), mostrarDescartar = true)

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithText("Si salís ahora, no se guarda este ejercicio.").assertIsDisplayed()
    }

    @Test
    fun elDiaResumeLosParametrosDeCadaEjercicio() {
        val estado = ConstructorRutinaUiState(
            nombreAlumno = "Tomás Medina",
            diaActual = 0,
            nombreDiaTexto = "Pecho y tríceps",
            borrador = BorradorRutina(
                listOf(BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio(press, 4, 8, 8, 90, 60.0, true)))),
            ),
        )
        rule.setContent {
            GlasserTheme {
                DiaRutinaContent(
                    state = estado,
                    snackbarHostState = SnackbarHostState(),
                    onVolver = {},
                    onNombreChange = {},
                    onAgregarEjercicio = {},
                    onEditarEjercicio = {},
                    onMoverEjercicio = { _, _ -> },
                    onQuitarEjercicio = {},
                )
            }
        }

        rule.onNodeWithText("1. Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("4 x 8 · descanso 1 min 30 s · 60 kg").assertIsDisplayed()
        rule.onNodeWithText("Pide RIR").assertIsDisplayed()
        rule.onNodeWithContentDescription("Quitar Press de banca plano con barra").assertIsEnabled()
        rule.onNodeWithText("Agregar ejercicio").assertIsEnabled()
    }
}
