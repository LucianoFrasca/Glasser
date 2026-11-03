package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Las alertas de un alumno: todos sus estados de engagement.md 6.4. */
@RunWith(AndroidJUnit4::class)
class AlertasContentTest {

    @get:Rule
    val rule = createComposeRule()

    private fun alerta(
        id: String,
        tipo: TipoDeAlerta = TipoDeAlerta.INACTIVIDAD,
        estado: EstadoDeAlerta = EstadoDeAlerta.ABIERTA,
        valor: Int? = 5,
    ) = Alerta(
        id = id,
        alumnoId = "a-1",
        tipo = tipo,
        estado = estado,
        semanaInicio = LocalDate.of(2026, 11, 2),
        creadaEn = Instant.parse("2026-11-03T12:00:00Z"),
        vistaEn = if (estado == EstadoDeAlerta.VISTA) Instant.parse("2026-11-03T13:00:00Z") else null,
        valor = valor,
    )

    private fun lista(
        abiertas: List<TarjetaDeAlerta> = emptyList(),
        vistas: List<TarjetaDeAlerta> = emptyList(),
        aviso: AvisoDeAlertas = AvisoDeAlertas.Ninguno,
        marcando: Set<String> = emptySet(),
        errores: Map<String, ErrorAlMarcar> = emptyMap(),
    ) = AlertasUiState(
        nombre = "Julia Pérez",
        pantalla = PantallaDeAlertas.Lista(abiertas, vistas),
        aviso = aviso,
        marcando = marcando,
        errores = errores,
    )

    private fun mostrar(
        state: AlertasUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onVolver: () -> Unit = {},
        onMarcarVista: (String) -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    AlertasContent(state, remember { SnackbarHostState() }, onVolver, onMarcarVista, onReintentar)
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
    fun muestraAbiertasYVistasConSusMensajesNeutros() {
        mostrar(
            lista(
                abiertas = listOf(TarjetaDeAlerta(alerta("al-1"))),
                vistas = listOf(TarjetaDeAlerta(alerta("al-2", TipoDeAlerta.SIN_ENTRENAR, EstadoDeAlerta.VISTA, valor = null))),
            ),
        )

        rule.onNodeWithText("Alertas · Julia Pérez").assertIsDisplayed()
        rule.onNodeWithText("Abiertas (1)").assertIsDisplayed()
        rule.onNodeWithText("No registra actividad hace 5 días.").assertIsDisplayed()
        rule.onNodeWithText("Vistas (1)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sin entrenar · Vista el 3 nov", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun inactividadYRachaVanEnUnaSolaTarjetaConElLargoDeLaRacha() {
        mostrar(lista(abiertas = listOf(TarjetaDeAlerta(alerta("al-1"), alerta("al-2", TipoDeAlerta.RACHA_PERDIDA, valor = 7)))))

        rule.onNodeWithText("No registra actividad hace 5 días.").assertIsDisplayed()
        rule.onNodeWithText("Tuvo una racha de 7 días que se cortó.").assertIsDisplayed()
        rule.onAllNodesWithText("Marcar vista").assertCountEquals(1)
    }

    @Test
    fun marcarVistaLlamaConLaTarjetaYTieneAreaTactilDe48dp() {
        var marcada: String? = null
        mostrar(lista(abiertas = listOf(TarjetaDeAlerta(alerta("al-1")))), onMarcarVista = { marcada = it })

        rule.onNodeWithContentDescription("Marcar como vista la alerta de Sin actividad de Julia Pérez")
            .assertAreaTactilDe48dp()
            .assertIsEnabled()
            .performClick()

        assertEquals("al-1", marcada)
    }

    @Test
    fun sinConexionDeshabilitaMarcarVistaYDiceElMotivoEnLaTarjeta() {
        mostrar(lista(abiertas = listOf(TarjetaDeAlerta(alerta("al-1"))), aviso = AvisoDeAlertas.SinConexion))

        rule.onNodeWithText("Estás sin conexión. Mostrando los últimos datos.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Marcar como vista la alerta de Sin actividad de Julia Pérez").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Marcar como vista la alerta de Sin actividad de Julia Pérez")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "No disponible sin conexión"))
        rule.onNodeWithText("Para marcar una alerta como vista necesitás conexión.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mientrasSeMarcaEseBotonQuedaDeshabilitadoYLosDemasNo() {
        mostrar(
            lista(
                abiertas = listOf(
                    TarjetaDeAlerta(alerta("al-1")),
                    TarjetaDeAlerta(alerta("al-2", TipoDeAlerta.SIN_ENTRENAR, valor = null)),
                ),
                marcando = setOf("al-1"),
            ),
        )

        rule.onNodeWithText("Marcando…").assertIsNotEnabled()
        rule.onNodeWithText("Marcar vista").performScrollTo().assertIsEnabled()
    }

    @Test
    fun unErrorAlMarcarSeDiceDentroDeEsaTarjeta() {
        mostrar(
            lista(
                abiertas = listOf(TarjetaDeAlerta(alerta("al-1"))),
                errores = mapOf("al-1" to ErrorAlMarcar.NoSePudo),
            ),
        )
        rule.onNodeWithText("No pudimos marcar la alerta. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Marcar vista").assertIsEnabled()
    }

    @Test
    fun unaAlertaQueYaNoEstaDisponibleLoDice() {
        mostrar(
            lista(
                abiertas = listOf(TarjetaDeAlerta(alerta("al-1"))),
                errores = mapOf("al-1" to ErrorAlMarcar.YaNoDisponible),
            ),
        )
        rule.onNodeWithText("Esta alerta ya no está disponible.").assertIsDisplayed()
    }

    @Test
    fun soloVistasOmiteAbiertasYLoDice() {
        mostrar(lista(vistas = listOf(TarjetaDeAlerta(alerta("al-2", estado = EstadoDeAlerta.VISTA)))))

        rule.onNodeWithText("No tenés alertas abiertas de Julia Pérez.").assertIsDisplayed()
        rule.onAllNodesWithText("Abiertas", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("Marcar vista").assertCountEquals(0)
    }

    @Test
    fun sinAlertasMuestraElVacio() {
        mostrar(lista())

        rule.onNodeWithText("No hay alertas de Julia Pérez").assertIsDisplayed()
        rule.onNodeWithText("Cuando haya algo para mirar, aparece acá.").assertIsDisplayed()
    }

    @Test
    fun sinConexionYSinCopiaOfreceReintentar() {
        var reintentos = 0
        mostrar(AlertasUiState(pantalla = PantallaDeAlertas.SinConexion), onReintentar = { reintentos++ })

        rule.onNodeWithText("Sin conexión. No pudimos traer las alertas.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun errorAlCargarMuestraElBannerYReintentar() {
        mostrar(AlertasUiState(pantalla = PantallaDeAlertas.Error))

        rule.onNodeWithText("No pudimos cargar las alertas. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun alumnoNoDisponibleOfreceVolver() {
        var volvio = 0
        mostrar(AlertasUiState(pantalla = PantallaDeAlertas.NoEncontrado), onVolver = { volvio++ })

        rule.onNodeWithText("No encontramos a este alumno.").assertIsDisplayed()
        rule.onNodeWithText("Volver").performClick()

        assertEquals(1, volvio)
    }

    @Test
    fun cargandoMuestraElEsqueletoSinAlertas() {
        mostrar(AlertasUiState())

        rule.onNodeWithText("Alertas").assertIsDisplayed()
        rule.onAllNodesWithText("Marcar vista").assertCountEquals(0)
    }

    @Test
    fun conFuenteDel200PorCientoA320dpMarcarVistaEsAlcanzableYSinCortes() {
        mostrar(
            lista(abiertas = listOf(TarjetaDeAlerta(alerta("al-1"), alerta("al-2", TipoDeAlerta.RACHA_PERDIDA, valor = 7)))),
            fontScale = 2f,
            anchoDp = 320,
        )

        rule.onNodeWithText("Tuvo una racha de 7 días que se cortó.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Marcar vista").performScrollTo().assertIsDisplayed().assertIsEnabled()
    }
}
