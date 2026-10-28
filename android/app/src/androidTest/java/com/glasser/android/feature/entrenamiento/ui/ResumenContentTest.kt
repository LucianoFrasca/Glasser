package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Resumen: las tres cifras, la línea de sincronización, el rechazo sin acciones y "Listo" (spec §8). */
@RunWith(AndroidJUnit4::class)
class ResumenContentTest {

    @get:Rule
    val rule = createComposeRule()

    private fun contenido(
        nombre: String? = "Tomás",
        volumenKg: Int = 4_320,
        series: Int = 12,
        duracion: DuracionDelResumen = DuracionDelResumen.Minutos(52),
        seriesRechazadas: Int = 0,
        envio: EnvioDelResumen? = EnvioDelResumen.ENVIADO,
        ejerciciosCambiados: Int = 0,
        ejerciciosExtra: Int = 0,
    ) = ResumenUiState.Contenido(
        nombre = nombre,
        posicionDelDia = 1,
        nombreDelDia = "Pecho y tríceps",
        volumenKg = volumenKg,
        series = series,
        duracion = duracion,
        seriesRechazadas = seriesRechazadas,
        envio = envio,
        ejerciciosCambiados = ejerciciosCambiados,
        ejerciciosExtra = ejerciciosExtra,
    )

    private var listos = 0

    private fun mostrar(state: ResumenUiState, fontScale: Float = 1f, anchoDp: Int? = null) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        ResumenContent(state = state, onListo = { listos++ })
                    }
                }
            }
        }
    }

    @Test
    fun muestraElTitularElDiaYLasTresCifras() {
        mostrar(contenido())

        rule.onNodeWithText("Entrenamiento terminado").assertIsDisplayed()
        rule.onNodeWithText("¡Muy bien, Tomás!").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("Volumen total").assertIsDisplayed()
        rule.onNodeWithText("4.320 kg").assertIsDisplayed()
        rule.onNodeWithText("Series").assertIsDisplayed()
        rule.onNodeWithText("12").assertIsDisplayed()
        rule.onNodeWithText("Duración").assertIsDisplayed()
        rule.onNodeWithText("52 min").assertIsDisplayed()
    }

    @Test
    fun laBarraSuperiorNoTieneFlechaParaVolver() {
        mostrar(contenido())

        rule.onNodeWithContentDescription("Volver").assertDoesNotExist()
    }

    @Test
    fun sinNombreElTitularNoNombraANadie() {
        mostrar(contenido(nombre = null))

        rule.onNodeWithText("¡Muy bien!").assertIsDisplayed()
    }

    @Test
    fun unaSesionSinSeriesMuestraCerosYLaDuracion() {
        mostrar(contenido(volumenKg = 0, series = 0, duracion = DuracionDelResumen.MenosDeUnMinuto))

        rule.onNodeWithText("0 kg").assertIsDisplayed()
        rule.onNodeWithText("0").assertIsDisplayed()
        rule.onNodeWithText("Menos de 1 min").assertIsDisplayed()
    }

    @Test
    fun conMasDeUnaHoraLaDuracionDiceHorasYMinutos() {
        mostrar(contenido(duracion = DuracionDelResumen.HorasYMinutos(1, 5)))

        rule.onNodeWithText("1 h 5 min").assertIsDisplayed()
    }

    @Test
    fun cadaCifraSeLeeComoUnElementoPropioParaTalkBack() {
        mostrar(contenido())

        rule.onNodeWithContentDescription("Volumen total: 4320 kilos").assertIsDisplayed()
        rule.onNodeWithContentDescription("Series: 12").assertIsDisplayed()
        rule.onNodeWithContentDescription("Duración: 52 minutos").assertIsDisplayed()
    }

    @Test
    fun lasLecturasUsanElSingularYLasHorasYMinutos() {
        mostrar(contenido(volumenKg = 1, duracion = DuracionDelResumen.HorasYMinutos(1, 1)))

        rule.onNodeWithContentDescription("Volumen total: 1 kilo").assertIsDisplayed()
        rule.onNodeWithContentDescription("Duración: 1 hora y 1 minuto").assertIsDisplayed()
    }

    @Test
    fun laLecturaDeMenosDeUnMinutoEsLlana() {
        mostrar(contenido(duracion = DuracionDelResumen.MenosDeUnMinuto))

        rule.onNodeWithContentDescription("Duración: menos de 1 minuto").assertIsDisplayed()
    }

    @Test
    fun conTodoEnviadoDiceGuardadoYEnviado() {
        mostrar(contenido(envio = EnvioDelResumen.ENVIADO))

        rule.onNodeWithText("Guardado y enviado.").assertIsDisplayed()
    }

    @Test
    fun conLoPendienteYSinConexionDiceQueSeEnviaCuandoHayaConexion() {
        mostrar(contenido(envio = EnvioDelResumen.GUARDADO_SIN_CONEXION))

        rule.onNodeWithText("Guardado en tu celular. Se envía cuando haya conexión.").assertIsDisplayed()
        rule.onNodeWithText("Guardado y enviado.").assertDoesNotExist()
    }

    @Test
    fun conLoPendienteYConexionDiceQueSeEstaEnviando() {
        mostrar(contenido(envio = EnvioDelResumen.ENVIANDO))

        rule.onNodeWithText("Guardado en tu celular. Enviando…").assertIsDisplayed()
    }

    @Test
    fun conSeriesRechazadasMuestraElBannerSinAcciones() {
        mostrar(contenido(seriesRechazadas = 2, envio = null))

        rule.onNodeWithText("2 series no se pudieron enviar. Tu coach no las va a ver.").assertIsDisplayed()
        rule.onNodeWithText("Guardado y enviado.").assertDoesNotExist()
        listOf("Ver detalle", "Entendido", "Reintentar", "Descartar").forEach {
            rule.onNodeWithText(it).assertDoesNotExist()
        }
        val banner = rule.onNode(hasText("2 series no se pudieron enviar", substring = true)).fetchSemanticsNode()
        assertFalse(banner.config.contains(SemanticsActions.OnClick))
    }

    @Test
    fun conUnaSerieRechazadaElBannerUsaElSingular() {
        mostrar(contenido(seriesRechazadas = 1, envio = null))

        rule.onNodeWithText("1 serie no se pudo enviar. Tu coach no la va a ver.").assertIsDisplayed()
    }

    @Test
    fun conRechazadasYPendientesLaLineaDePendienteVaDebajoDelBanner() {
        mostrar(contenido(seriesRechazadas = 1, envio = EnvioDelResumen.ENVIANDO))

        val banner = rule.onNodeWithText("1 serie no se pudo enviar", substring = true).getBoundsInRoot()
        val linea = rule.onNodeWithText("Guardado en tu celular. Enviando…").getBoundsInRoot()
        assertTrue("la línea de pendiente va debajo del banner", linea.top >= banner.bottom)
    }

    @Test
    fun listoEsUnBotonDe56DpAAnchoCompletoEnLaMitadInferiorYSeTocaUnaVez() {
        mostrar(contenido())

        val boton = rule.onNodeWithText("Listo").assertIsDisplayed().assertHeightIsAtLeast(56.dp).assertAreaTactilDe48dp()
        val limites = boton.getUnclippedBoundsInRoot()
        val pantalla = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("Listo está en la mitad inferior", limites.top >= pantalla.height / 2)
        assertTrue("Listo ocupa casi todo el ancho", limites.width >= pantalla.width - 48.dp)

        boton.performClick()
        assertEquals(1, listos)
    }

    @Test
    fun listoEsElUnicoControlDeLaPantalla() {
        mostrar(contenido(seriesRechazadas = 1, envio = null))

        assertEquals(1, rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size)
    }

    @Test
    fun siNoSePuedeAbrirDiceQueNoSePudoYOfreceVolverAHoy() {
        mostrar(ResumenUiState.NoDisponible)

        rule.onNodeWithText("No pudimos abrir este entrenamiento").assertIsDisplayed()
        rule.onNodeWithText("Volver a Hoy").assertIsDisplayed().performClick()
        assertEquals(1, listos)
    }

    @Test
    fun hastaQueRoomRespondeNoSeDibujaNadaDelContenido() {
        mostrar(ResumenUiState.Cargando)

        rule.onNodeWithText("Entrenamiento terminado").assertIsDisplayed()
        rule.onNodeWithText("Volumen total").assertDoesNotExist()
        rule.onNodeWithText("Listo").assertDoesNotExist()
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpSeriesYDuracionSeApilanYNingunaCifraSeCorta() {
        mostrar(
            contenido(volumenKg = 1_234_567, duracion = DuracionDelResumen.HorasYMinutos(12, 34), seriesRechazadas = 2),
            fontScale = 2f,
            anchoDp = 320,
        )

        val series = rule.onNodeWithContentDescription("Series: 12").performScrollTo().assertIsDisplayed().getBoundsInRoot()
        val duracion = rule.onNodeWithContentDescription("Duración: 12 horas y 34 minutos")
            .performScrollTo().assertIsDisplayed().getBoundsInRoot()
        assertTrue("Duración va debajo de Series", duracion.top >= series.bottom)
        assertEquals("Series y Duración alineadas a la izquierda", series.left, duracion.left)

        // Las cifras crecen con la fuente: pueden pasar a otra línea, pero ninguna línea se sale de su caja ni de la pantalla.
        listOf("1.234.567 kg", "12 h 34 min").forEach { cifra ->
            rule.onNodeWithText(cifra).performScrollTo().assertIsDisplayed()
            val nodo = rule.onNode(hasText(cifra), useUnmergedTree = true)
            val resultados = mutableListOf<TextLayoutResult>()
            nodo.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(resultados)
            val texto = resultados.single()
            (0 until texto.lineCount).forEach { linea ->
                assertTrue("\"$cifra\" se corta a lo ancho", texto.getLineRight(linea) <= texto.size.width + 0.5f)
            }
            assertFalse("\"$cifra\" se corta a lo alto", texto.didOverflowHeight)
            assertTrue("\"$cifra\" se sale de la pantalla", nodo.getBoundsInRoot().right <= 320.dp)
        }
    }

    @Test
    fun conFuenteAl200ListoPasaDentroDelScrollYSigueAlcanzable() {
        mostrar(contenido(seriesRechazadas = 3), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Listo").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, listos)
    }

    @Test
    fun conFuenteAl200LaBarraSuperiorTieneSuTituloComoEncabezado() {
        mostrar(contenido(), fontScale = 2f, anchoDp = 320)

        rule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText("Entrenamiento terminado"),
        ).assertIsDisplayed()
    }

    // Ejercicios cambiados y extra (spec 13.6)

    @Test
    fun conSoloEjerciciosCambiadosLaLineaDiceCuantosYQueLaRutinaSigueIgual() {
        mostrar(contenido(ejerciciosCambiados = 1))
        rule.onNodeWithText("Hiciste 1 ejercicio cambiado. Tu rutina sigue igual.").assertIsDisplayed()
    }

    @Test
    fun conVariosEjerciciosCambiadosUsaElPlural() {
        mostrar(contenido(ejerciciosCambiados = 2))

        rule.onNodeWithText("Hiciste 2 ejercicios cambiados. Tu rutina sigue igual.").assertIsDisplayed()
    }

    @Test
    fun conSoloExtrasLaLineaDiceCuantos() {
        mostrar(contenido(ejerciciosExtra = 3))

        rule.onNodeWithText("Hiciste 3 ejercicios extra. Tu rutina sigue igual.").assertIsDisplayed()
    }

    @Test
    fun conAmbosLaLineaLosJuntaEnUnaSolaFrase() {
        mostrar(contenido(ejerciciosCambiados = 1, ejerciciosExtra = 2))

        rule.onNodeWithText("Hiciste 1 ejercicio cambiado y 2 ejercicios extra. Tu rutina sigue igual.").assertIsDisplayed()
    }

    @Test
    fun sinCambiosNiExtrasNoHayLineaYLosNumerosSiguenSiendoDeTodasLasSeries() {
        mostrar(contenido())

        rule.onNodeWithText("Tu rutina sigue igual.", substring = true).assertDoesNotExist()
        rule.onNodeWithText("12").assertIsDisplayed()
    }

    @Test
    fun laLineaVaEntreLaTarjetaYLaSincronizacionYConFuenteGrandeSeLeeEntera() {
        mostrar(contenido(ejerciciosCambiados = 1, ejerciciosExtra = 2), fontScale = 2f, anchoDp = 320)

        val linea = rule.onNodeWithText("Hiciste 1 ejercicio cambiado y 2 ejercicios extra. Tu rutina sigue igual.")
            .performScrollTo()
            .assertIsDisplayed()
        val envio = rule.onNodeWithText("Guardado y enviado.").performScrollTo()
        assertTrue(
            "la línea va antes de la sincronización",
            linea.fetchSemanticsNode().boundsInRoot.top < envio.fetchSemanticsNode().boundsInRoot.top,
        )
    }
}
