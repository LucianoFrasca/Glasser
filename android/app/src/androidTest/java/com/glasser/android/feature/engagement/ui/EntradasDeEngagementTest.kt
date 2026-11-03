package com.glasser.android.feature.engagement.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Las dos tarjetas de engagement del detalle del alumno (engagement.md 4.5 y 6.5). */
@RunWith(AndroidJUnit4::class)
class EntradasDeEngagementTest {

    @get:Rule
    val rule = createComposeRule()

    private fun mostrar(alertasAbiertas: Int?, onAbrirAlertas: () -> Unit = {}, onAbrirResumen: () -> Unit = {}) {
        rule.setContent {
            GlasserTheme { EntradasDeEngagement(alertasAbiertas, onAbrirAlertas, onAbrirResumen) }
        }
    }

    @Test
    fun muestraLasDosTarjetasConElContadorDeAbiertas() {
        mostrar(alertasAbiertas = 2)

        rule.onNodeWithText("Alertas", substring = true).assertIsDisplayed()
        rule.onNodeWithText("2 abiertas", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Resumen semanal").assertIsDisplayed()
    }

    @Test
    fun conUnaSolaAlertaDiceUnaAbierta() {
        mostrar(alertasAbiertas = 1)

        rule.onNodeWithText("1 abierta", substring = true).assertIsDisplayed()
    }

    @Test
    fun siNoSeConoceElContadorNoSeDibujaElChipPeroLaTarjetaSigue() {
        mostrar(alertasAbiertas = null)

        rule.onNodeWithText("Alertas").assertIsDisplayed()
        rule.onAllNodesWithText("abierta", substring = true).assertCountEquals(0)
    }

    @Test
    fun cadaTarjetaAbreSuPantallaYTieneAlMenos48dp() {
        var alertas = 0
        var resumen = 0
        mostrar(alertasAbiertas = 0, onAbrirAlertas = { alertas++ }, onAbrirResumen = { resumen++ })

        rule.onNodeWithText("Alertas", substring = true).assertAreaTactilDe48dp().performClick()
        rule.onNodeWithText("Resumen semanal").assertAreaTactilDe48dp().performClick()

        assertEquals(1, alertas)
        assertEquals(1, resumen)
    }
}
