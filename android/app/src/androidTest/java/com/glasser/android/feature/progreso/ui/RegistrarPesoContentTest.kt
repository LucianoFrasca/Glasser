package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Registrar peso: el valor precargado, la fecha, los errores de validación, el reemplazo del mismo día y los toques que
 * cuesta guardar (docs/diseno/progreso.md 6.2 y 10).
 */
@RunWith(AndroidJUnit4::class)
class RegistrarPesoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val hoy = LocalDate.of(2026, 10, 30)

    private val unPeso = RegistroDePeso("p", hoy, 725, EstadoDePeso.ENVIADO)

    private val precargado = RegistrarPesoUiState(hoy = hoy, texto = "72,5", cargado = true, ultimoPesoDecimas = 725)

    private fun mostrar(
        state: RegistrarPesoUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onCerrar: () -> Unit = {},
        onPesoChange: (String) -> Unit = {},
        onPesoPaso: (Double) -> Unit = {},
        onFechaChange: (LocalDate) -> Unit = {},
        onGuardar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    RegistrarPesoContent(
                        state = state,
                        onCerrar = onCerrar,
                        onPesoChange = onPesoChange,
                        onPesoPaso = onPesoPaso,
                        onFechaChange = onFechaChange,
                        onGuardar = onGuardar,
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

    @Test
    fun conElUltimoPesoPrecargadoYHoyElegidoSeGuardaDeInmediato() {
        mostrar(precargado)

        rule.onNode(hasText("72,5") and hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithText("Hoy").assertIsSelected()
        rule.onNodeWithText("Guardar peso").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun sinNingunPesoElCampoVaVacioYNoSePuedeGuardar() {
        mostrar(RegistrarPesoUiState(hoy = hoy, cargado = true))

        rule.onNodeWithText("72").assertIsDisplayed()
        rule.onNodeWithText("Guardar peso").assertIsNotEnabled()
    }

    @Test
    fun registrarElPesoTipicoDesdeProgresoCuestaDosToques() {
        var guardados = 0
        rule.setContent {
            GlasserTheme {
                var registrando by remember { mutableStateOf(false) }
                if (!registrando) {
                    ProgresoContent(
                        state = ProgresoUiState(
                            hoy = hoy,
                            cargando = false,
                            peso = ProgresoDePeso(
                                historial = listOf(unPeso),
                                actual = unPeso,
                                variacionDesdeInicioDecimas = null,
                                variacionDesdeAnteriorDecimas = null,
                            ),
                        ),
                        snackbarHostState = SnackbarHostState(),
                        onIrAHoy = {},
                        onIrAEntrenar = {},
                        onIrANutricion = {},
                        onIrAPerfil = {},
                        onRegistrarPeso = { registrando = true },
                        onSacarFoto = {},
                        onVerTodas = {},
                        onAbrirFoto = {},
                        onRevisarConsentimiento = {},
                        onBorrarPeso = {},
                        onReintentar = {},
                    )
                } else {
                    RegistrarPesoContent(
                        state = precargado,
                        onCerrar = {},
                        onPesoChange = {},
                        onPesoPaso = {},
                        onFechaChange = {},
                        onGuardar = { guardados++ },
                    )
                }
            }
        }

        rule.onNodeWithText("Registrá tu peso").performClick()
        rule.onNodeWithText("Guardar peso").performClick()

        assertEquals(1, guardados)
    }

    @Test
    fun cambiarElValorConElStepperSumaUnToque() {
        val pasos = mutableListOf<Double>()
        var guardados = 0
        mostrar(precargado, onPesoPaso = { pasos += it }, onGuardar = { guardados++ })

        rule.onNodeWithContentDescription("Sumar 0,5 kilos").performClick()
        rule.onNodeWithText("Guardar peso").performClick()

        assertEquals(listOf(73.0), pasos)
        assertEquals(1, guardados)
    }

    @Test
    fun unValorFueraDeRangoMuestraElErrorYDeshabilitaGuardar() {
        mostrar(precargado.copy(texto = "19"))

        rule.onNodeWithText("Ingresá un peso entre 20 y 500 kg.").assertIsDisplayed()
        rule.onNodeWithText("Guardar peso").assertIsNotEnabled()
    }

    @Test
    fun masDeUnDecimalYTextoMuestranSuMensaje() {
        mostrar(precargado.copy(texto = "72,55"))
        rule.onNodeWithText("Usá un solo decimal, por ejemplo 72,5.").assertIsDisplayed()
    }

    @Test
    fun unTextoQueNoEsUnNumeroMuestraSuMensaje() {
        mostrar(precargado.copy(texto = "7a"))
        rule.onNodeWithText("Ingresá un número válido.").assertIsDisplayed()
    }

    @Test
    fun unValorMuyDistintoDelUltimoAvisaPeroNoBloquea() {
        mostrar(precargado.copy(texto = "90"))

        rule.onNodeWithText("Es muy distinto de tu último peso (72,5 kg). Revisalo antes de guardar.").assertIsDisplayed()
        rule.onNodeWithText("Guardar peso").assertIsEnabled()
    }

    @Test
    fun conUnPesoYaCargadoEseDiaElTextoAnticipaElReemplazo() {
        mostrar(precargado.copy(pesoDelDia = 730))

        rule.onNode(hasText("Ya tenés un peso cargado el", substring = true) and hasText("73 kg. Se reemplaza por este.", substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun sinPesoEseDiaElTextoDiceQueSiHayUnoSeReemplaza() {
        mostrar(precargado)

        rule.onNode(hasText("Si ya cargaste un peso ese día, se reemplaza.", substring = true)).assertIsDisplayed()
    }

    @Test
    fun losChipsDeFechaElijenHoyAyerYOtroDia() {
        val elegidas = mutableListOf<LocalDate>()
        mostrar(precargado, onFechaChange = { elegidas += it })

        rule.onNodeWithText("Ayer").performClick()
        rule.onNodeWithText("Hoy").performClick()

        assertEquals(listOf(hoy.minusDays(1), hoy), elegidas)
    }

    @Test
    fun otroDiaAbreUnSelectorConLosSieteDias() {
        val elegidas = mutableListOf<LocalDate>()
        mostrar(precargado, onFechaChange = { elegidas += it })

        rule.onNodeWithText("Otro día").performClick()

        rule.onNode(isDialog()).assertIsDisplayed()
        rule.onNodeWithText("Elegí el día").assertIsDisplayed()
        rule.onNodeWithText("Hoy, ", substring = true).assertAreaTactilDe48dp()
        rule.onNodeWithText("Ayer, ", substring = true).performClick()

        assertEquals(listOf(hoy.minusDays(1)), elegidas)
    }

    @Test
    fun conOtroDiaElegidoElChipLoDiceYEstaSeleccionado() {
        mostrar(precargado.copy(fecha = hoy.minusDays(3)))

        rule.onNode(hasText("Otro día: ", substring = true)).assertIsSelected()
    }

    @Test
    fun siFallaElGuardadoLocalElBannerLoDiceYElValorSeConserva() {
        mostrar(precargado.copy(errorAlGuardar = true))

        rule.onNodeWithText("No pudimos guardar tu peso. Probá de nuevo.").assertIsDisplayed()
        rule.onNode(hasText("72,5") and hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithText("Guardar peso").assertIsEnabled()
    }

    @Test
    fun mientrasSeGuardaElBotonNoResponde() {
        mostrar(precargado.copy(guardando = true))

        rule.onNodeWithText("Guardar peso").assertIsNotEnabled()
    }

    @Test
    fun elBotonCerrarVuelveSinGuardar() {
        var cerrado = 0
        mostrar(precargado, onCerrar = { cerrado++ })

        rule.onNodeWithContentDescription("Cerrar").assertAreaTactilDe48dp().performClick()

        assertEquals(1, cerrado)
    }

    @Test
    fun conFuenteAl200ATresientosVeinteDpGuardarPesoSigueAlcanzable() {
        var guardados = 0
        mostrar(precargado, fontScale = 2f, anchoDp = 320, onGuardar = { guardados++ })

        // El pie con "Guardar peso" es fijo: no está dentro del scroll del contenido.
        rule.onNodeWithText("Guardar peso").assertIsDisplayed().performClick()
        rule.onNodeWithText("Otro día").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Restar 0,5 kilos").performScrollTo().assertAreaTactilDe48dp()

        assertEquals(1, guardados)
    }

    @Test
    fun enElSelectorElDiaElegidoEsUnRadioSeleccionadoYLosDemasNo() {
        mostrar(precargado)

        rule.onNodeWithText("Otro día").performClick()

        rule.onNodeWithText("Hoy, ", substring = true).assertIsSelected()
        rule.onNodeWithText("Ayer, ", substring = true).assertIsNotSelected()
    }
}
