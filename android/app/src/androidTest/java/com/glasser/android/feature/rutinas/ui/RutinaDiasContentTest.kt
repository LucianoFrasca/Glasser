package com.glasser.android.feature.rutinas.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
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

/** Pantalla A del constructor: estados, acciones por día y botón de guardar deshabilitado. */
@RunWith(AndroidJUnit4::class)
class RutinaDiasContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val press = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

    private val conDos = ConstructorRutinaUiState(
        nombreAlumno = "Tomás Medina",
        borrador = BorradorRutina(
            listOf(
                BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(press))),
                BorradorDia("Día 2"),
            ),
        ),
    )

    private fun mostrar(
        state: ConstructorRutinaUiState,
        mostrarDescartar: Boolean = false,
        onAgregarDia: () -> Unit = {},
        onMoverDia: (Int, Int) -> Unit = { _, _ -> },
        onQuitarDia: (Int) -> Unit = {},
        onConfirmarQuitarDia: () -> Unit = {},
        onDescartar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema {
                RutinaDiasContent(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    mostrarDescartar = mostrarDescartar,
                    onVolver = {},
                    onAgregarDia = onAgregarDia,
                    onAbrirDia = {},
                    onMoverDia = onMoverDia,
                    onQuitarDia = onQuitarDia,
                    onConfirmarQuitarDia = onConfirmarQuitarDia,
                    onCancelarQuitarDia = {},
                    onSeguirEditando = {},
                    onDescartar = onDescartar,
                )
            }
        }
    }

    @Composable
    private fun Tema(content: @Composable () -> Unit) = GlasserTheme { content() }

    @Test
    fun sinDiasExplicaPorQueNoSePuedeGuardarYOfreceAgregarUno() {
        var agregados = 0
        mostrar(ConstructorRutinaUiState(nombreAlumno = "Tomás Medina"), onAgregarDia = { agregados++ })

        rule.onNodeWithText("Rutina de Tomás Medina").assertIsDisplayed()
        rule.onNodeWithText("Todavía no hay días").assertIsDisplayed()
        rule.onNodeWithText("Agregá un día para empezar a armar la rutina de Tomás Medina.").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsNotEnabled()
        rule.onNodeWithText("Disponible cuando se conecte el guardado.").assertIsDisplayed()

        rule.onNodeWithText("Agregá un día").performClick()
        assertEquals(1, agregados)
    }

    @Test
    fun conDiasMuestraResumenNombreYChipDeDiaSinEjercicios() {
        mostrar(conDos)

        rule.onNodeWithText("2 días · 1 ejercicio").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("Sin ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsNotEnabled()
    }

    @Test
    fun elPrimerDiaNoSePuedeSubirYElUltimoNoSePuedeBajar() {
        mostrar(conDos)

        rule.onNodeWithContentDescription("Subir el Día 1").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Bajar el Día 1").assertIsEnabled()
        rule.onNodeWithContentDescription("Subir el Día 2").assertIsEnabled()
        rule.onNodeWithContentDescription("Bajar el Día 2").assertIsNotEnabled()
    }

    @Test
    fun losBotonesDeLaTarjetaNoQuedanTapadosPorLaTarjetaClickeable() {
        val pedidos = mutableListOf<Pair<Int, Int>>()
        val quitados = mutableListOf<Int>()
        mostrar(conDos, onMoverDia = { indice, delta -> pedidos += indice to delta }, onQuitarDia = { quitados += it })

        rule.onNodeWithContentDescription("Bajar el Día 1").performClick()
        rule.onNodeWithContentDescription("Subir el Día 2").performClick()
        rule.onNodeWithContentDescription("Quitar el Día 2").performClick()

        assertEquals(listOf(0 to 1, 1 to -1), pedidos)
        assertEquals(listOf(1), quitados)
    }

    @Test
    fun conValidacionVisibleListaLosDiasSinEjercicios() {
        mostrar(conDos.copy(validacionVisible = true))

        rule.onNodeWithText("Revisá la rutina antes de guardarla.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("El Día 2 no tiene ejercicios.", substring = true).assertIsDisplayed()
    }

    @Test
    fun alLlegarASieteDiasElBotonDeAgregarSeDeshabilitaYLoExplica() {
        val sieteDias = ConstructorRutinaUiState(
            borrador = BorradorRutina(List(7) { BorradorDia("Día ${it + 1}") }),
        )
        mostrar(sieteDias)

        rule.onNodeWithText("Agregá un día").assertIsNotEnabled()
        rule.onNodeWithText("Una rutina puede tener hasta 7 días.").assertIsDisplayed()
    }

    @Test
    fun quitarUnDiaConEjerciciosPideConfirmacion() {
        var confirmados = 0
        mostrar(conDos.copy(diaPorQuitar = 0), onConfirmarQuitarDia = { confirmados++ })

        rule.onNodeWithText("¿Quitar el Día 1?").assertIsDisplayed()
        rule.onNodeWithText("Vas a perder el ejercicio que cargaste en este día.").assertIsDisplayed()
        rule.onNodeWithText("quitar día").performClick()

        assertEquals(1, confirmados)
    }

    @Test
    fun salirConCambiosOfreceSeguirEditandoODescartar() {
        var descartados = 0
        mostrar(conDos, mostrarDescartar = true, onDescartar = { descartados++ })

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithText("seguir editando").assertIsDisplayed()
        rule.onNodeWithText("descartar").performClick()

        assertEquals(1, descartados)
    }
}
