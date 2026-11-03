package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Tu semana": todos sus estados de engagement.md 6.2. */
@RunWith(AndroidJUnit4::class)
class TuSemanaContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val ultimaCerrada = LocalDate.of(2026, 10, 26)
    private val ahora = Instant.parse("2026-11-03T12:00:00Z")

    private fun resumen(
        entrenamientos: Int = 4,
        registradas: Int = 17,
        asignadas: Int = 21,
        adherencia: Long? = 81,
        peso: Long? = -80,
    ) = ResumenSemanal(
        alumnoId = "a-1",
        semanaInicio = ultimaCerrada,
        semanaFin = ultimaCerrada.plusDays(6),
        entrenamientos = entrenamientos,
        series = if (entrenamientos == 0) 0 else 18,
        volumenCentesimasKg = if (entrenamientos == 0) 0 else 1_245_000,
        comidasRegistradas = registradas,
        comidasAsignadas = asignadas,
        adherenciaCentesimas = adherencia,
        rachaAlCierre = 5,
        variacionPesoCentesimasKg = peso,
        calculadoEn = Instant.parse("2026-11-02T11:14:00Z"),
        actualizadoEn = Instant.parse("2026-11-03T09:00:00Z"),
    )

    private fun estado(
        contenido: ContenidoDeSemana,
        semana: LocalDate = ultimaCerrada,
        sinEnviar: Boolean = false,
    ) = TuSemanaUiState(semana, ultimaCerrada, contenido, sinEnviar)

    private fun mostrar(
        state: TuSemanaUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onVolver: () -> Unit = {},
        onRevisarConsentimiento: () -> Unit = {},
        onAnterior: () -> Unit = {},
        onSiguiente: () -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    TuSemanaContent(state, onVolver, onRevisarConsentimiento, onAnterior, onSiguiente, onReintentar, ahora)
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
    fun contenidoMuestraEntrenamientosComidasRachaYPeso() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Tu semana").assertIsDisplayed()
        rule.onNodeWithText("26 oct al 1 nov").assertIsDisplayed()
        rule.onNodeWithText("Semana pasada").assertIsDisplayed()
        rule.onNodeWithText("4 veces").assertIsDisplayed()
        rule.onNodeWithText("18 series · 12.450 kg de volumen").assertIsDisplayed()
        rule.onNodeWithText("17 de 21 asignadas registradas").assertIsDisplayed()
        rule.onNodeWithText("5 días").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Bajaste 0,8 kg").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Lo que se sincronice después puede no aparecer.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laAdherenciaLlevaSuEstadoParaTalkBack() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "81 por ciento de adherencia"))
            .assertExists()
    }

    @Test
    fun semanaSinActividadMuestraCerosSinJuicio() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(entrenamientos = 0, registradas = 0, adherencia = 0, peso = null))))

        rule.onNodeWithText("0 veces").assertIsDisplayed()
        rule.onNodeWithText("Esta semana no hubo registros.").assertIsDisplayed()
        rule.onNodeWithText("0 de 21 asignadas registradas").assertIsDisplayed()
    }

    @Test
    fun sinComidasAsignadasNoHayBarraNiPorcentaje() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(registradas = 0, asignadas = 0, adherencia = null))))

        rule.onNodeWithText("No tenías comidas asignadas esta semana.").assertIsDisplayed()
        rule.onNodeWithText("% de adherencia", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun adherenciaNullNoMuestraCeroPorCiento() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(adherencia = null))))

        rule.onNodeWithText("17 de 21 asignadas registradas").assertIsDisplayed()
        rule.onNodeWithText("% de adherencia", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun pesoNullDiceQueNoHayDatosYNoEscondeLaFila() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(peso = null))))

        rule.onNodeWithText("Peso").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sin datos de peso esta semana.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pesoQueSubeYSinCambiosUsanTextoNeutro() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(peso = 150))))
        rule.onNodeWithText("Subiste 1,5 kg").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pesoSinCambiosLoDice() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(peso = 0))))
        rule.onNodeWithText("Sin cambios en el peso").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun enLaUltimaCerradaLaSiguienteEstaDeshabilitadaYDiceElMotivo() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Semana siguiente").assertIsNotEnabled()
        rule.onNodeWithText("Semana anterior").assertIsEnabled()
        rule.onNodeWithText("Es la última semana cerrada.").assertIsDisplayed()
    }

    @Test
    fun losBotonesDeSemanaTienen48DpYDescribenLaSemanaDeDestino() {
        var anterior = 0
        var siguiente = 0
        mostrar(
            estado(ContenidoDeSemana.Resumen(resumen()), semana = ultimaCerrada.minusWeeks(1)),
            onAnterior = { anterior++ },
            onSiguiente = { siguiente++ },
        )

        rule.onNodeWithContentDescription("Semana anterior, del 12 de octubre al 18 de octubre")
            .assertAreaTactilDe48dp().performClick()
        rule.onNodeWithContentDescription("Semana siguiente, del 26 de octubre al 1 de noviembre")
            .assertAreaTactilDe48dp().performClick()
        assertEquals(1, anterior)
        assertEquals(1, siguiente)
        rule.onNodeWithText("Hace 2 semanas").assertIsDisplayed()
    }

    @Test
    fun enElLimiteDeDoceSemanasLaAnteriorDiceQueNoHayMas() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen()), semana = ultimaCerrada.minusWeeks(SEMANAS_HACIA_ATRAS)))

        rule.onNodeWithText("Semana anterior").assertIsNotEnabled()
        rule.onNodeWithText("No hay resúmenes más atrás.").assertIsDisplayed()
    }

    @Test
    fun sinResumenTodaviaMuestraElVacioSinBotonesDeSemana() {
        mostrar(estado(ContenidoDeSemana.SinResumenTodavia))

        rule.onNodeWithText("Todavía no hay resumen").assertIsDisplayed()
        rule.onNodeWithText("Cuando termine tu primera semana completa vas a ver cómo te fue.").assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").assertDoesNotExist()
        rule.onNodeWithText("Semana siguiente").assertDoesNotExist()
    }

    @Test
    fun sinResumenDeEsaSemanaOfreceVolverALaSiguiente() {
        var siguiente = 0
        mostrar(
            estado(ContenidoDeSemana.SinResumenDeEsaSemana, semana = ultimaCerrada.minusWeeks(3)),
            onSiguiente = { siguiente++ },
        )

        rule.onNodeWithText("No hay resumen de esa semana.").assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").assertIsNotEnabled()
        rule.onNodeWithText("Volver a la semana siguiente").assertAreaTactilDe48dp().performClick()
        assertEquals(1, siguiente)
    }

    @Test
    fun sinConsentimientoLoExplicaConCalmaYOfreceRevisarloSinBotonesDeSemana() {
        var revisado = 0
        mostrar(estado(ContenidoDeSemana.SinConsentimiento), onRevisarConsentimiento = { revisado++ })

        rule.onNodeWithText("Para ver tu resumen necesitás aceptar el uso de tus datos de salud.").assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").assertDoesNotExist()
        rule.onNodeWithText("Revisar consentimiento").assertAreaTactilDe48dp().performClick()
        assertEquals(1, revisado)
    }

    @Test
    fun a320DpConFuenteAl130PorCientoLosDosBotonesSeLeenEnterosYSonAlcanzables() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())), fontScale = 1.3f, anchoDp = 320)

        rule.onNodeWithText("Semana anterior").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithText("Semana siguiente").assertIsDisplayed().assertAreaTactilDe48dp()
    }

    @Test
    fun sinConexionSinCopiaOfreceReintentar() {
        var reintentos = 0
        mostrar(estado(ContenidoDeSemana.SinConexion), onReintentar = { reintentos++ })

        rule.onNodeWithText("Sin conexión. No pudimos traer el resumen de esta semana.").assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").assertIsEnabled()
        rule.onNodeWithText("Reintentar").assertAreaTactilDe48dp().performClick()
        assertEquals(1, reintentos)
    }

    @Test
    fun sinConexionConCopiaMuestraActualizadoHaceSinBanner() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(), AvisoDeResumen.SinConexion)))

        rule.onNodeWithText("Actualizado hace 3 h").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("No pudimos cargar el resumen. Probá de nuevo.").assertDoesNotExist()
    }

    @Test
    fun errorConCopiaMuestraElResumenYElBanner() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(), AvisoDeResumen.ConError)))

        rule.onNodeWithText("4 veces").assertIsDisplayed()
        rule.onNodeWithText("No pudimos cargar el resumen. Probá de nuevo.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun errorSinCopiaMuestraElBannerYReintentar() {
        mostrar(estado(ContenidoDeSemana.Error))

        rule.onNodeWithText("No pudimos cargar el resumen. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun cargandoMuestraElEsqueletoConLaCabeceraYLosBotones() {
        mostrar(estado(ContenidoDeSemana.Cargando))

        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Cargando tu semana"))
            .assertIsDisplayed()
        rule.onNodeWithText("26 oct al 1 nov").assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").assertIsDisplayed()
    }

    @Test
    fun registrosSinEnviarSoloSeAvisanEnLaUltimaCerrada() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen()), sinEnviar = true))

        rule.onNodeWithText("Tenés registros sin enviar: pueden no estar en este resumen.")
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun registrosSinEnviarNoSeAvisanEnUnaSemanaMasVieja() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen()), semana = ultimaCerrada.minusWeeks(1), sinEnviar = true))

        rule.onNodeWithText("Tenés registros sin enviar", substring = true).assertDoesNotExist()
    }

    @Test
    fun volverTieneAreaTactilYLlamaAVolver() {
        var volvio = 0
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())), onVolver = { volvio++ })

        rule.onNodeWithContentDescription("Volver").assertAreaTactilDe48dp().performClick()
        assertEquals(1, volvio)
    }

    @Test
    fun conFuenteAl200PorCientoLosBotonesSeApilanYSonAlcanzables() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())), fontScale = 2f)

        rule.onNodeWithText("Semana anterior").performScrollTo().assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithText("Es la última semana cerrada.").performScrollTo().assertIsDisplayed()
    }
}
