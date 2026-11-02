package com.glasser.android.feature.nutricion.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Hoja de parámetros del alimento: porción, cantidad, cálculo y errores (estados 20 a 24). */
@RunWith(AndroidJUnit4::class)
class ParametrosAlimentoSheetTest {

    @get:Rule
    val rule = createComposeRule()

    private val yogur = Alimento(
        id = "a-yogur",
        nombre = "Yogur natural",
        marca = null,
        codigoBarras = null,
        fuente = FuenteDeAlimento.GLOBAL,
        porciones = listOf(
            Porcion("p-pote", "Pote 200 g", 20_000, Macros(10_000, 1_000, 1_500, 0), base = true),
            Porcion("p-100", "100 g", 10_000, Macros(5_000, 500, 750, 0), base = false),
        ),
    )

    private val alta get() = checkNotNull(FormularioAlimento.alta(yogur))

    private fun mostrar(
        formulario: FormularioAlimento,
        onPorcionElegida: (String) -> Unit = {},
        onAlternarPorciones: () -> Unit = {},
        onCantidadPaso: (Double) -> Unit = {},
        onConfirmar: () -> Unit = {},
        onQuitar: () -> Unit = {},
        onCerrar: () -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                ParametrosAlimentoSheet(
                    formulario = formulario,
                    onPorcionElegida = onPorcionElegida,
                    onAlternarPorciones = onAlternarPorciones,
                    onCantidadChange = {},
                    onCantidadPaso = onCantidadPaso,
                    onConfirmar = onConfirmar,
                    onQuitar = onQuitar,
                    onCerrar = onCerrar,
                )
            }
        }
    }

    @Test
    fun conLosValoresIniciales_muestraLaPorcionLaCantidadUnoYElCalculo() {
        var agregados = 0
        mostrar(alta, onConfirmar = { agregados++ })

        rule.onNodeWithText("Yogur natural").assertIsDisplayed()
        rule.onNodeWithText("Pote 200 g").assertIsDisplayed()
        rule.onNodeWithText("100 kcal · P 10 · C 15 · G 0").assertIsDisplayed()
        rule.onNodeWithText("Agregar alimento").assertIsEnabled().performClick()

        assertEquals(1, agregados)
    }

    @Test
    fun conCantidadUnoYMedio_elCalculoEsCantidadPorLosMacrosDeLaPorcion() {
        mostrar(alta.copy(cantidadTexto = "1,5"))

        rule.onNodeWithText("150 kcal · P 15 · C 22,5 · G 0").assertIsDisplayed()
    }

    @Test
    fun conCantidadCero_explicaConTextoBloqueaElBotonYNoCalcula() {
        mostrar(alta.copy(cantidadTexto = "0"))

        rule.onNodeWithText("La cantidad tiene que ser mayor que 0.").assertIsDisplayed()
        rule.onNodeWithText("Agregar alimento").assertIsNotEnabled()
        rule.onNodeWithText("0 kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun conCantidadMayorAlMaximo_explicaElMaximo() {
        mostrar(alta.copy(cantidadTexto = "10000"))

        rule.onNodeWithText("La cantidad máxima es 9.999,99.").assertIsDisplayed()
        rule.onNodeWithText("Agregar alimento").assertIsNotEnabled()
    }

    @Test
    fun conPuntoComoDecimal_esFormatoInvalidoYPideComa() {
        mostrar(alta.copy(cantidadTexto = "1.5"))

        rule.onNodeWithText("Escribí la cantidad con coma, por ejemplo 1,5.").assertIsDisplayed()
        rule.onNodeWithText("Agregar alimento").assertIsNotEnabled()
        rule.onNodeWithText("kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun conCantidadVacia_pideUnaCantidad() {
        mostrar(alta.copy(cantidadTexto = ""))

        rule.onNodeWithText("Ingresá una cantidad.").assertIsDisplayed()
        rule.onNodeWithText("Agregar alimento").assertIsNotEnabled()
    }

    @Test
    fun losBotonesMasYMenosAvisanElValorNuevo() {
        val pasos = mutableListOf<Double>()
        mostrar(alta, onCantidadPaso = { pasos += it })

        rule.onNodeWithContentDescription("Sumar a la cantidad").performClick()
        rule.onNodeWithContentDescription("Restar a la cantidad").performClick()

        assertEquals(listOf(1.5, 0.5), pasos)
    }

    @Test
    fun elegirPorcion_muestraTodasConSuTildeYAvisaLaElegida() {
        val elegidas = mutableListOf<String>()
        mostrar(alta.copy(eligiendoPorcion = true), onPorcionElegida = { elegidas += it })

        rule.onNodeWithText("100 g").assertIsDisplayed()
        rule.onNodeWithText("100 g").performClick()

        assertEquals(listOf("p-100"), elegidas)
    }

    @Test
    fun unAlimentoDelPlanVigenteExplicaQueLaPorcionSeCambiaVolviendoAElegirlo() {
        val deLaPorcionElegida = alta.copy(porciones = alta.porciones.take(1), porcionesCompletas = false, claveEnEdicion = 7)
        mostrar(deLaPorcionElegida)

        rule.onNodeWithText("Para usar otra porción, quitá el alimento y volvé a elegirlo: queda al final de la comida.").assertIsDisplayed()
    }

    @Test
    fun alEditarUnAlimento_ofreceGuardarCambiosYQuitarlo() {
        var quitados = 0
        var guardados = 0
        mostrar(alta.copy(claveEnEdicion = 7), onQuitar = { quitados++ }, onConfirmar = { guardados++ })

        rule.onNodeWithText("Quitar alimento").performClick()
        rule.onNodeWithText("Guardar cambios").performClick()

        assertEquals(1, quitados)
        assertEquals(1, guardados)
    }

    @Test
    fun elBotonCerrarAvisa() {
        var cierres = 0
        mostrar(alta, onCerrar = { cierres++ })

        rule.onNodeWithContentDescription("Cerrar").performClick()

        assertEquals(1, cierres)
    }
}
