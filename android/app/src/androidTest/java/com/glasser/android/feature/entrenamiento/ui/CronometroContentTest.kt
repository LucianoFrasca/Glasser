package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cronómetro de descanso: estados, controles, accesibilidad y fuente grande (spec §7). */
@RunWith(AndroidJUnit4::class)
class CronometroContentTest {

    @get:Rule
    val rule = createComposeRule()

    private fun contenido(
        fase: FaseDeDescanso = FaseDeDescanso.CORRIENDO,
        restanteSegundos: Int = 72,
        progreso: Float = 0.2f,
        puedeSumar30s: Boolean = true,
        cambiaDeEjercicio: Boolean = false,
        deshacer: DeshacerDisponible? = null,
    ) = CronometroUiState.Contenido(
        serie = SerieRegistradaEnDescanso(2, "Press de banca plano con barra", 6_000, 9, 2),
        fase = fase,
        restanteSegundos = restanteSegundos,
        progreso = progreso,
        totalSegundos = 90,
        puedeSumar30s = puedeSumar30s,
        siguiente = if (cambiaDeEjercicio) {
            SiguienteDelCronometro("er-2", "Remo con barra", numero = 1, de = 3, cambiaDeEjercicio = true)
        } else {
            SiguienteDelCronometro("er-1", "Press de banca plano con barra", numero = 3, de = 4, cambiaDeEjercicio = false)
        },
        deshacer = deshacer,
    )

    private class Llamados {
        var sumar = 0
        var omitir = 0
        var registrar = 0
        var deshacer = 0
        var avisoPuntual = 0
    }

    private val llamados = Llamados()

    private fun mostrar(
        state: CronometroUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        avisos: AvisosDelSistema = AvisosDelSistema(),
    ) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        CronometroContent(
                            state = state,
                            snackbarHostState = SnackbarHostState(),
                            onSumar30s = { llamados.sumar++ },
                            onOmitir = { llamados.omitir++ },
                            onRegistrarSerie = { llamados.registrar++ },
                            onDeshacer = { llamados.deshacer++ },
                            avisos = avisos,
                            onActivarAvisoPuntual = { llamados.avisoPuntual++ },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun corriendoMuestraLaSerieRegistradaElTiempoElTotalYLoQueSigue() {
        mostrar(contenido())

        rule.onNodeWithText("Descanso").assertIsDisplayed()
        rule.onNodeWithText("Serie 2 registrada").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra · 60 kg × 9 · RIR 2").assertIsDisplayed()
        rule.onNodeWithText("Descansá").assertIsDisplayed()
        rule.onNodeWithText("01:12").assertIsDisplayed()
        rule.onNodeWithText("Descanso total: 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Siguiente: Serie 3 de 4").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("+30 s").assertIsDisplayed()
        rule.onNodeWithText("Omitir descanso").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed()
    }

    @Test
    fun unaSerieSinRirNoDiceRir() {
        mostrar(
            contenido().copy(serie = SerieRegistradaEnDescanso(1, "Remo", 8_000, 12, null)),
        )

        rule.onNodeWithText("Remo · 80 kg × 12").assertIsDisplayed()
    }

    @Test
    fun conPocoTiempoDiceYaCasiYSigueOfreciendoOmitir() {
        mostrar(contenido(fase = FaseDeDescanso.POR_TERMINAR, restanteSegundos = 8))

        rule.onNodeWithText("Ya casi").assertIsDisplayed()
        rule.onNodeWithText("00:08").assertIsDisplayed()
        rule.onNodeWithText("Omitir descanso").assertIsDisplayed()
    }

    @Test
    fun terminadoMuestraCeroDiceListoYYaNoOfreceOmitir() {
        mostrar(contenido(fase = FaseDeDescanso.TERMINADO, restanteSegundos = 0, progreso = 1f))

        rule.onNodeWithText("00:00").assertIsDisplayed()
        rule.onNodeWithText("Listo, seguí con la serie 3").assertIsDisplayed()
        rule.onNodeWithText("Omitir descanso").assertDoesNotExist()
        rule.onNodeWithText("+30 s").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed()
    }

    @Test
    fun siLaSerieQueSigueEsDeOtroEjercicioElTextoEmpiezaPorElEjercicio() {
        mostrar(contenido(cambiaDeEjercicio = true))

        rule.onNodeWithText("Siguiente: Remo con barra").assertIsDisplayed()
        rule.onNodeWithText("Serie 1 de 3").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 1").assertIsDisplayed()
    }

    @Test
    fun sumarTreintaSegundosSeDeshabilitaConNueveMinutosYMedio() {
        mostrar(contenido(restanteSegundos = 570, puedeSumar30s = false))

        rule.onNodeWithText("+30 s").assertIsNotEnabled()
        rule.onNodeWithText("09:30").assertIsDisplayed()
    }

    @Test
    fun cadaBotonLlamaASuAccionEnUnToque() {
        mostrar(contenido())

        rule.onNodeWithText("+30 s").performClick()
        rule.onNodeWithText("Omitir descanso").performClick()
        rule.onNodeWithText("Registrar serie 3").performClick()

        assertEquals(1, llamados.sumar)
        assertEquals(1, llamados.omitir)
        assertEquals(1, llamados.registrar)
    }

    @Test
    fun lasAccionesTienenAreaTactilDe48DpYRegistrarSerieEstaEnLaMitadInferior() {
        mostrar(contenido())

        rule.onNodeWithText("+30 s").assertAreaTactilDe48dp()
        rule.onNodeWithText("Omitir descanso").assertAreaTactilDe48dp()
        val registrar = rule.onNodeWithText("Registrar serie 3").assertHeightIsAtLeast(56.dp).assertAreaTactilDe48dp()
        val pantalla = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("Registrar serie está en la mitad inferior", registrar.getUnclippedBoundsInRoot().top > pantalla.height / 2)
        assertTrue("los dos botones compactos reparten el ancho", rule.onNodeWithText("+30 s").getUnclippedBoundsInRoot().width > 100.dp)
    }

    @Test
    fun elTiempoSeLeeComoDuracionYNoEsRegionViva() {
        mostrar(contenido())

        val tiempo = rule.onNodeWithContentDescription("Tiempo de descanso restante: unos 1 minuto 20 segundos")
        tiempo.assertIsDisplayed()
        assertTrue(!tiempo.fetchSemanticsNode().config.contains(SemanticsProperties.LiveRegion))
    }

    @Test
    fun soloElEstadoEsRegionVivaYAnunciaLoJustoDeCadaFase() {
        val viva = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        mostrar(contenido(fase = FaseDeDescanso.CORRIENDO))
        rule.onNode(viva and hasText("Descansá")).assertIsDisplayed()
    }

    @Test
    fun yaCasiConservaSuTextoNaturalYNoQuedaFijoUnAnuncio() {
        mostrar(contenido(fase = FaseDeDescanso.POR_TERMINAR, restanteSegundos = 10))

        // "Quedan 10 segundos" sale como anuncio puntual (CronometroScreen), no como descripción del nodo visible.
        val nodo = rule.onNodeWithText("Ya casi").assertIsDisplayed().fetchSemanticsNode()
        assertTrue(!nodo.config.contains(SemanticsProperties.LiveRegion))
        rule.onNodeWithContentDescription("Quedan 10 segundos").assertDoesNotExist()
    }

    @Test
    fun laDescripcionDelTiempoCambiaPorDecenasYOfreceElValorExactoComoAccion() {
        mostrar(contenido(restanteSegundos = 71))

        val tiempo = rule.onNodeWithContentDescription("Tiempo de descanso restante: unos 1 minuto 20 segundos")
        tiempo.assertIsDisplayed()
        val acciones = tiempo.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Escuchar el tiempo exacto"), acciones.map { it.label })
    }

    @Test
    fun conDiezSegundosOMenosLaDescripcionDelTiempoEsFija() {
        mostrar(contenido(fase = FaseDeDescanso.POR_TERMINAR, restanteSegundos = 7))

        rule.onNodeWithContentDescription("Tiempo de descanso restante: 10 segundos o menos").assertIsDisplayed()
    }

    @Test
    fun mientrasDuraLaVentanaDeshacerTambienEsUnaAccionDeTalkBack() {
        mostrar(contenido(deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", 2)))

        val bloque = rule.onNodeWithText("Serie 2 registrada", useUnmergedTree = false).fetchSemanticsNode()
        val acciones = bloque.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Deshacer serie 2 de Press de banca plano con barra"), acciones.map { it.label })
        acciones.single().action()
        assertEquals(1, llamados.deshacer)
    }

    @Test
    fun sinVentanaElBloqueDeLaSerieNoOfreceAccionDeDeshacer() {
        mostrar(contenido(deshacer = null))

        val bloque = rule.onNodeWithText("Serie 2 registrada").fetchSemanticsNode()
        assertTrue(!bloque.config.contains(SemanticsActions.CustomActions))
    }

    @Test
    fun conNotificacionesDenegadasHayUnaLineaSinBloquear() {
        mostrar(contenido(), avisos = AvisosDelSistema(notificacionesDenegadas = true))

        rule.onNodeWithText("Activá los avisos en Ajustes para enterarte cuando termine el descanso.").assertIsDisplayed()
        rule.onNodeWithText("Activar aviso puntual").assertDoesNotExist()
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun sinAlarmaExactaOfreceActivarElAvisoPuntual() {
        mostrar(contenido(), avisos = AvisosDelSistema(faltaAvisoPuntual = true))

        rule.onNodeWithText("Con la pantalla bloqueada, el aviso puede demorarse.").assertIsDisplayed()
        rule.onNodeWithText("Activar aviso puntual").assertIsDisplayed().assertAreaTactilDe48dp().performClick()
        assertEquals(1, llamados.avisoPuntual)
    }

    @Test
    fun sinAvisosPendientesNoHayLineasDeAvisos() {
        mostrar(contenido())

        rule.onNodeWithText("Activar aviso puntual").assertDoesNotExist()
        rule.onNodeWithText("Activá los avisos", substring = true).assertDoesNotExist()
    }

    @Test
    fun conElTopeElMasTreintaExplicaPorQueEstaDeshabilitado() {
        mostrar(contenido(restanteSegundos = 570, puedeSumar30s = false))

        rule.onNodeWithContentDescription("+30 s, sumar 30 segundos al descanso")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Llegaste al máximo de 10 minutos"))
    }

    @Test
    fun alTerminarElAnuncioDiceQueSigueLaSerie() {
        val viva = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        mostrar(contenido(fase = FaseDeDescanso.TERMINADO, restanteSegundos = 0, progreso = 1f))
        rule.onNode(
            viva and SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Descanso terminado, seguí con la serie 3"),
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun losBotonesTienenNombreAccesibleYLaBarraEsDecorativa() {
        mostrar(contenido())

        rule.onNodeWithContentDescription("+30 s, sumar 30 segundos al descanso").assertIsDisplayed()
        rule.onNodeWithContentDescription("Registrar serie 3 de Press de banca plano con barra").assertIsDisplayed()
        // La barra es decorativa: no entra al árbol de accesibilidad.
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertDoesNotExist()
    }

    @Test
    fun conLaVentanaAbiertaOfreceDeshacerLaSerieGuardada() {
        mostrar(contenido(deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", 2)))

        rule.onNodeWithText("Serie guardada").assertIsDisplayed()
        rule.onNodeWithText("Deshacer").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Deshacer serie 2 de Press de banca plano con barra").performClick()
        assertEquals(1, llamados.deshacer)
    }

    @Test
    fun sinVentanaNoOfreceDeshacer() {
        mostrar(contenido(deshacer = null))

        rule.onNodeWithText("Serie guardada").assertDoesNotExist()
        rule.onNodeWithText("Deshacer").assertDoesNotExist()
    }

    @Test
    fun cargandoNoMuestraBotones() {
        mostrar(CronometroUiState.Cargando)

        rule.onNodeWithText("Descanso").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 3").assertDoesNotExist()
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpTodoSeVeYElNumeroNoPasaDe1Coma3() {
        mostrar(
            contenido(restanteSegundos = 600, puedeSumar30s = false),
            fontScale = 2f,
            anchoDp = 320,
        )

        val numero = rule.onNodeWithText("10:00").assertIsDisplayed()
        assertTrue("el número entra en 280 dp", numero.getUnclippedBoundsInRoot().width <= 280.dp)
        rule.onNodeWithText("Descansá").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        // Con fuente grande lo secundario cierra el scroll del cuerpo; el pie queda con Registrar y el aviso.
        val registrar = rule.onNodeWithText("Registrar serie 3").getUnclippedBoundsInRoot()
        val omitir = rule.onNodeWithText("Omitir descanso").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("+30 s").assertIsDisplayed()
        assertTrue("Omitir descanso queda arriba del pie", omitir.getUnclippedBoundsInRoot().bottom <= registrar.top)
    }

    // Ejercicios cambiados y extra (spec 13.5)

    /** Tras una serie de un extra sin nada planificado pendiente: lo que sigue es otra serie del propio extra. */
    private fun deUnExtraSinNadaPendiente(fase: FaseDeDescanso = FaseDeDescanso.CORRIENDO) = contenido(
        fase = fase,
        restanteSegundos = if (fase == FaseDeDescanso.TERMINADO) 0 else 72,
        progreso = if (fase == FaseDeDescanso.TERMINADO) 1f else 0.2f,
    ).copy(
        serie = SerieRegistradaEnDescanso(1, "Face pull", 1_500, 12, null),
        siguiente = SiguienteDelCronometro("x-1", "Face pull", numero = 2, de = null, cambiaDeEjercicio = false),
    )

    @Test
    fun trasUnExtraSinNadaPendienteDiceSiguienteSerieExtraYComoSeguir() {
        mostrar(deUnExtraSinNadaPendiente())

        rule.onNodeWithText("Serie 1 registrada").assertIsDisplayed()
        rule.onNodeWithText("Face pull · 15 kg × 12").assertIsDisplayed()
        rule.onNodeWithText("Descanso total: 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Siguiente: Serie 2 (extra)").assertIsDisplayed()
        rule.onNodeWithText("Face pull").assertIsDisplayed()
        rule.onNodeWithText("Si no querés sumar más, omití el descanso y finalizá.").assertIsDisplayed()
        rule.onNodeWithText("Siguiente: Serie 2 de", substring = true).assertDoesNotExist()
    }

    @Test
    fun elPieDiceRegistrarSerieExtraYAbreRegistrarSerieDelExtra() {
        mostrar(deUnExtraSinNadaPendiente())

        rule.onNodeWithText("Registrar serie 2 (extra)").assertHeightIsAtLeast(56.dp).assertIsDisplayed()
        rule.onNodeWithContentDescription("Registrar serie 2 de Face pull").performClick()

        assertEquals(1, llamados.registrar)
    }

    @Test
    fun alTerminarElDescansoDeUnExtraInvitaASumarOtraSerieOFinalizar() {
        val viva = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        mostrar(deUnExtraSinNadaPendiente(FaseDeDescanso.TERMINADO))

        rule.onNodeWithText("Listo, sumá otra serie o finalizá.").assertIsDisplayed()
        rule.onNode(
            viva and SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Descanso terminado, podés sumar otra serie o finalizar."),
            ),
        ).assertIsDisplayed()
        rule.onNodeWithText("Listo, seguí con la serie", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Registrar serie 2 (extra)").assertIsDisplayed()
    }

    @Test
    fun trasUnExtraConPlanificadosPendientesElSiguienteEsElPrimeroIncompletoConSuTotal() {
        mostrar(
            contenido(cambiaDeEjercicio = true).copy(
                serie = SerieRegistradaEnDescanso(1, "Face pull", 1_500, 12, null),
            ),
        )

        rule.onNodeWithText("Siguiente: Remo con barra").assertIsDisplayed()
        rule.onNodeWithText("Serie 1 de 3").assertIsDisplayed()
        rule.onNodeWithText("Si no querés sumar más, omití el descanso y finalizá.").assertDoesNotExist()
        rule.onNodeWithText("Registrar serie 1").assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ElTextoDeSumarOtraSerieSePartePeroElPieSigueVisible() {
        mostrar(deUnExtraSinNadaPendiente(FaseDeDescanso.TERMINADO), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Listo, sumá otra serie o finalizá.").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 2 (extra)").assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("Si no querés sumar más, omití el descanso y finalizá.").performScrollTo().assertIsDisplayed()
    }
}
