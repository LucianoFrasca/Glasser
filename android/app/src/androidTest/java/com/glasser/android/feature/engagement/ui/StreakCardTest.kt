package com.glasser.android.feature.engagement.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.engagement.domain.Racha
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La tarjeta de racha de Hoy: todos sus estados de engagement.md 6.1. */
@RunWith(AndroidJUnit4::class)
class StreakCardTest {

    @get:Rule
    val rule = createComposeRule()

    private val ahora = Instant.parse("2026-11-03T12:00:00Z")

    private fun racha(
        actual: Int = 5,
        maxima: Int = 12,
        ultimaActividad: LocalDate? = LocalDate.of(2026, 11, 2),
        enRiesgoHoy: Boolean = false,
        dias: Int = 4,
    ) = Racha(actual, maxima, ultimaActividad, enRiesgoHoy, dias, Instant.parse("2026-11-03T09:00:00Z"))

    private fun mostrar(
        estado: RachaUiState,
        fontScale: Float = 1f,
        onVerSemana: () -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                StreakCard(estado = estado, ahora = ahora, onVerSemana = onVerSemana, onReintentar = onReintentar)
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
    fun contenidoMuestraRachaMaximaYDiasActivos() {
        mostrar(RachaUiState.Contenido(racha()))

        rule.onNodeWithText("Tu racha").assertIsDisplayed()
        rule.onNodeWithText("5 días").assertIsDisplayed()
        rule.onNodeWithText("Tu máxima fue de 12 días").assertIsDisplayed()
        rule.onNodeWithText("4 de 7 días activos esta semana", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Actualizado", substring = true).assertDoesNotExist()
    }

    @Test
    fun laBarraDeDiasActivosLlevaElEstadoParaTalkBack() {
        mostrar(RachaUiState.Contenido(racha(dias = 4)))

        val barra = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .onFirst()
        val descripcion = barra.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("4 de 7 días activos esta semana", descripcion)
    }

    @Test
    fun diasActivosFueraDeRangoNoRompenLaTarjeta() {
        mostrar(RachaUiState.Contenido(racha(dias = 9)))

        val barra = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .onFirst()
        assertEquals("7 de 7 días activos esta semana", barra.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
    }

    @Test
    fun enRiesgoInvitaConCalmaSinIconoNiAlarma() {
        mostrar(RachaUiState.Contenido(racha(enRiesgoHoy = true)))

        rule.onNodeWithText("Hoy sumás un día si registrás un entrenamiento o una comida.").assertIsDisplayed()
    }

    @Test
    fun conRegistrosPendientesLaLineaDePendienteReemplazaALaDeRiesgo() {
        mostrar(RachaUiState.Contenido(racha(enRiesgoHoy = true), hayPendientes = true))

        rule.onNodeWithText("Lo que registraste sin conexión se suma a tu racha cuando se sincronice.").assertIsDisplayed()
        rule.onNodeWithText("Hoy sumás un día", substring = true).assertDoesNotExist()
    }

    @Test
    fun rachaEnCeroNoEsUnFracasoYMuestraLaMaximaSiLaHay() {
        mostrar(RachaUiState.Contenido(racha(actual = 0, maxima = 3, dias = 0)))

        rule.onNodeWithText("Todavía no tenés racha").assertIsDisplayed()
        rule.onNodeWithText("Registrá un entrenamiento o una comida para empezarla.").assertIsDisplayed()
        rule.onNodeWithText("Tu máxima fue de 3 días").assertIsDisplayed()
    }

    @Test
    fun alumnoSinActividadVeLaInvitacionYNoLaBarra() {
        mostrar(RachaUiState.Contenido(racha(actual = 0, maxima = 0, ultimaActividad = null, dias = 0)))

        rule.onNodeWithText("Empezá tu racha").assertIsDisplayed()
        rule.onNodeWithText("Cada día que registrés un entrenamiento o una comida suma.").assertIsDisplayed()
        rule.onNodeWithText("de 7 días activos", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun sinConexionMuestraActualizadoHaceSinBannerDeError() {
        mostrar(RachaUiState.Contenido(racha(), Actualizacion.SinConexion))

        rule.onNodeWithText("Actualizado hace 3 h").assertIsDisplayed()
        rule.onNodeWithText("No pudimos actualizar tu racha.").assertDoesNotExist()
    }

    @Test
    fun conErrorDelServidorMantieneLaRachaYLoDice() {
        mostrar(RachaUiState.Contenido(racha(), Actualizacion.ConError))

        rule.onNodeWithText("5 días").assertIsDisplayed()
        rule.onNodeWithText("No pudimos actualizar tu racha.").assertIsDisplayed()
        rule.onNodeWithText("Actualizado hace 3 h").assertIsDisplayed()
    }

    @Test
    fun cargandoMuestraElEsqueletoSinTextos() {
        mostrar(RachaUiState.Cargando)

        rule.onNodeWithText("Ver tu semana").assertDoesNotExist()
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Cargando tu racha"))
            .assertIsDisplayed()
    }

    @Test
    fun sinDatosOfreceReintentarYSeLlama() {
        var reintentos = 0
        mostrar(RachaUiState.SinDatos(sinConexion = false), onReintentar = { reintentos++ })

        rule.onNodeWithText("No pudimos mostrar tu racha.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertAreaTactilDe48dp().performClick()
        assertEquals(1, reintentos)
    }

    @Test
    fun sinDatosYSinConexionLoDiceConSuTexto() {
        mostrar(RachaUiState.SinDatos(sinConexion = true))

        rule.onNodeWithText("Sin conexión. No pudimos mostrar tu racha.").assertIsDisplayed()
    }

    @Test
    fun verTuSemanaEsUnBotonDe48DpQueNavega() {
        var abierta = false
        mostrar(RachaUiState.Contenido(racha()), onVerSemana = { abierta = true })

        rule.onNode(hasText("Ver tu semana") and hasClickAction()).assertAreaTactilDe48dp().performClick()
        assertEquals(true, abierta)
    }

    @Test
    fun conFuenteAl200PorCientoSigueAlcanzableYSinTextoCortado() {
        mostrar(RachaUiState.Contenido(racha(enRiesgoHoy = true), Actualizacion.SinConexion), fontScale = 2f)

        rule.onNodeWithText("Hoy sumás un día si registrás un entrenamiento o una comida.").assertIsDisplayed()
        rule.onNodeWithText("Ver tu semana").assertIsDisplayed().assertTextContains("Ver tu semana")
    }

    @Test
    fun ningunTextoEsAlarmista() {
        mostrar(RachaUiState.Contenido(racha(enRiesgoHoy = true)))

        listOf("perder", "perdiste", "fallar", "!").forEach { prohibido ->
            rule.onNodeWithText(prohibido, substring = true, ignoreCase = true).assertDoesNotExist()
        }
    }
}

