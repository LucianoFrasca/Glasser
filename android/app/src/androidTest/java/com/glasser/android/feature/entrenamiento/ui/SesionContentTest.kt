package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Sesión: los ejercicios del día, el botón del pie, "Deshacer", finalizar y sus estados (spec §5). */
@RunWith(AndroidJUnit4::class)
class SesionContentTest {

    @get:Rule
    val rule = createComposeRule()

    private fun ejercicio(
        numero: Int,
        nombre: String,
        estado: EstadoDeEjercicio,
        planificadas: Int = 4,
        series: List<SerieDeSesion> = emptyList(),
        ultimaVez: UltimaVezDeEjercicio? = null,
        cargaSugeridaKg: Double? = null,
        nota: String? = null,
        descanso: Int = 90,
    ) = EjercicioDeSesion(
        ejercicioRutinaId = "er-$numero",
        numero = numero,
        nombre = nombre,
        estado = estado,
        seriesPlanificadas = planificadas,
        repeticionesMin = 8,
        repeticionesMax = 12,
        descansoSegundos = descanso,
        ultimaVez = ultimaVez,
        cargaSugeridaKg = cargaSugeridaKg,
        nota = nota,
        series = series,
    )

    private val press = ejercicio(
        numero = 1,
        nombre = "Press de banca plano con barra",
        estado = EstadoDeEjercicio.ACTUAL,
        series = listOf(
            SerieDeSesion(1, 6_000, 10, 2, MarcaDeEnvio.NINGUNA),
            SerieDeSesion(2, 6_000, 9, null, MarcaDeEnvio.SIN_ENVIAR),
        ),
        ultimaVez = UltimaVezDeEjercicio(6_000, 10),
        cargaSugeridaKg = 60.0,
        nota = "Pausa de un segundo abajo",
    )
    private val aperturas = ejercicio(2, "Aperturas con mancuernas", EstadoDeEjercicio.PENDIENTE, planificadas = 3, descanso = 60)
    private val fondos = ejercicio(
        numero = 3,
        nombre = "Fondos en banco",
        estado = EstadoDeEjercicio.COMPLETO,
        planificadas = 1,
        series = listOf(SerieDeSesion(1, 8_000, 12, null, MarcaDeEnvio.NO_SE_PUDO_ENVIAR)),
    )

    private fun contenido(
        ejercicios: List<EjercicioDeSesion> = listOf(press, aperturas, fondos),
        sinConexion: Boolean = false,
        proxima: ProximaSerie? = ProximaSerie("er-1", "Press de banca plano con barra", 3),
        faltan: Int = 5,
        hayAlgunaSerie: Boolean = true,
        deshacer: DeshacerDisponible? = null,
        confirmandoFinalizar: Boolean = false,
        finalizando: Boolean = false,
        descanso: DescansoEnSesion? = null,
        extras: List<ExtraDeSesion> = emptyList(),
        cambiado: EjercicioCambiado? = null,
    ) = SesionUiState.Contenido(
        posicionDelDia = 1,
        nombreDelDia = "Pecho y tríceps",
        ejercicios = ejercicios,
        sinConexion = sinConexion,
        proxima = proxima,
        seriesQueFaltan = faltan,
        hayAlgunaSerie = hayAlgunaSerie,
        deshacer = deshacer,
        confirmandoFinalizar = confirmandoFinalizar,
        finalizando = finalizando,
        descanso = descanso,
        extras = extras,
        cambiado = cambiado,
    )

    private val todoHecho = contenido(
        ejercicios = listOf(fondos.copy(series = listOf(SerieDeSesion(1, 8_000, 12, null, MarcaDeEnvio.NINGUNA)))),
        proxima = null,
        faltan = 0,
    )

    private class Llamados {
        val registrar = mutableListOf<String>()
        val cambiar = mutableListOf<String>()
        var agregar = 0
        var cambioAtendido = 0
        val descartados = mutableListOf<String>()
        var deshacer = 0
        var cronometro = 0
        var finalizar = 0
        var seguir = 0
        var confirmar = 0
        var volver = 0
        var volverAHoy = 0
    }

    private val llamados = Llamados()

    @Composable
    private fun Pantalla(state: SesionUiState, snackbarHostState: SnackbarHostState) {
        SesionContent(
            state = state,
            snackbarHostState = snackbarHostState,
            onVolver = { llamados.volver++ },
            onVolverAHoy = { llamados.volverAHoy++ },
            onRegistrarSerie = { llamados.registrar += it },
            onCambiarEjercicio = { llamados.cambiar += it },
            onAgregarEjercicio = { llamados.agregar++ },
            onCambioAtendido = { llamados.cambioAtendido++ },
            onAbrirCronometro = { llamados.cronometro++ },
            onDeshacer = { llamados.deshacer++ },
            onDeshacerDescartado = { llamados.descartados += it },
            onFinalizar = { llamados.finalizar++ },
            onSeguirEntrenando = { llamados.seguir++ },
            onConfirmarFinalizar = { llamados.confirmar++ },
        )
    }

    private fun mostrar(
        state: SesionUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        snackbarHostState: SnackbarHostState = SnackbarHostState(),
    ) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        Pantalla(state, snackbarHostState)
                    }
                }
            }
        }
    }

    @Test
    fun muestraElDiaYUnaTarjetaPorEjercicioConSuEstadoPorTexto() {
        mostrar(contenido())

        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("1. Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("2. Aperturas con mancuernas").assertIsDisplayed()
        rule.onNodeWithText("3. Fondos en banco").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("En curso").assertIsDisplayed()
        rule.onNodeWithText("Pendiente").assertIsDisplayed()
        rule.onNodeWithText("Completo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaTarjetaMuestraProgresoParametrosUltimaVezCargaSugeridaYNota() {
        mostrar(contenido())

        rule.onNodeWithText("2 de 4 series").assertIsDisplayed()
        rule.onNodeWithText("8-12 repeticiones · descanso 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 60 kg × 10").assertIsDisplayed()
        rule.onNodeWithText("Carga sugerida: 60 kg").assertIsDisplayed()
        rule.onNodeWithText("Nota: Pausa de un segundo abajo").assertIsDisplayed()
        // Sin historial.
        rule.onNodeWithText("0 de 3 series").assertIsDisplayed()
        rule.onNodeWithText("Todavía no lo hiciste").assertIsDisplayed()
    }

    @Test
    fun sinDescansoDiceSinDescanso() {
        mostrar(contenido(ejercicios = listOf(ejercicio(1, "Dominadas", EstadoDeEjercicio.ACTUAL, descanso = 0))))

        rule.onNodeWithText("8-12 repeticiones · sin descanso").assertIsDisplayed()
    }

    @Test
    fun cadaSerieRegistradaEsUnaLineaConSuMarcaDeEnvio() {
        mostrar(contenido())

        rule.onNodeWithText("Serie 1 · 60 kg × 10 · RIR 2").assertIsDisplayed()
        rule.onNodeWithText("Serie 2 · 60 kg × 9 · Sin enviar").assertIsDisplayed()
        rule.onNodeWithText("Serie 1 · 80 kg × 12 · No se pudo enviar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unaSerieConPesoConDecimalesSeMuestraConComa() {
        val conDecimales = press.copy(series = listOf(SerieDeSesion(1, 6_250, 8, null, MarcaDeEnvio.NINGUNA)))
        mostrar(contenido(ejercicios = listOf(conDecimales)))

        rule.onNodeWithText("Serie 1 · 62,5 kg × 8").assertIsDisplayed()
    }

    @Test
    fun laTarjetaActualSeLeeComoUnSoloElementoParaTalkBack() {
        mostrar(contenido())

        rule.onNodeWithContentDescription(
            "Press de banca plano con barra, ejercicio 1. 2 de 4 series. " +
                "8 a 12 repeticiones, descanso 1 minuto 30 segundos. Última vez: 60 kilos por 10. " +
                "Carga sugerida 60 kilos. Con nota: Pausa de un segundo abajo. " +
                "Serie 1, 60 kilos por 10, RIR 2. Serie 2, 60 kilos por 9, sin enviar.",
        ).assertIsDisplayed()
    }

    @Test
    fun noSePuedeEnviarSeLeeEnLaTarjetaYLaFilaTraeElIconoDeAviso() {
        mostrar(contenido())

        rule.onNodeWithContentDescription(
            "Fondos en banco, ejercicio 3. 1 de 1 serie. Serie 1, 80 kilos por 12, no se pudo enviar.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elBotonDelPieRegistraLaProximaSerieDe56DpAAnchoCompletoEnLaMitadInferior() {
        mostrar(contenido())

        val boton = rule.onNodeWithText("Registrar serie 3").assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(56.dp)
        val limites = boton.getUnclippedBoundsInRoot()
        val pantalla = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("el botón está en la mitad inferior", limites.top > pantalla.height / 2)
        assertTrue("el botón ocupa el ancho", limites.width >= pantalla.width - 48.dp)

        rule.onNodeWithContentDescription("Registrar serie 3 de Press de banca plano con barra").performClick()
        assertEquals(listOf("er-1"), llamados.registrar)
    }

    @Test
    fun tocarCualquierTarjetaAbreRegistrarSerieDeEseEjercicioSinRespetarElOrden() {
        mostrar(contenido())

        rule.onNodeWithText("2. Aperturas con mancuernas").performClick()
        rule.onNodeWithText("3. Fondos en banco").performScrollTo().performClick()

        assertEquals(listOf("er-2", "er-3"), llamados.registrar)
    }

    @Test
    fun finalizarEstaAlFinalDelScrollYElBotonDelPieSigueSiendoRegistrar() {
        mostrar(contenido())

        rule.onNodeWithText("Finalizar entrenamiento").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(1, llamados.finalizar)
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed()
    }

    @Test
    fun conTodoHechoElBotonDelPieEsFinalizarYElDelFinalDelScrollDesaparece() {
        mostrar(todoHecho)

        rule.onAllNodesWithText("Finalizar entrenamiento").assertCountEquals(1)
        rule.onNodeWithText("Registrar serie 3").assertDoesNotExist()
        rule.onNodeWithText("Finalizar entrenamiento").assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(1, llamados.finalizar)
    }

    @Test
    fun mientrasSeFinalizaLosBotonesNoSePuedenVolverATocar() {
        mostrar(contenido(finalizando = true))

        rule.onNodeWithText("Registrar serie 3").assertIsNotEnabled()
    }

    @Test
    fun elDialogoDeFinalizarDiceCuantasSeriesFaltanYOfreceSeguirEntrenando() {
        mostrar(contenido(confirmandoFinalizar = true, faltan = 5))

        rule.onNodeWithText("¿Finalizar el entrenamiento?").assertIsDisplayed()
        rule.onNodeWithText(
            "Te faltan 5 series de las que planificó tu coach. " +
                "Si finalizás ahora, no vas a poder sumar más series a este entrenamiento.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Seguir entrenando").performClick()
        rule.onNodeWithText("Finalizar").performClick()

        assertEquals(1, llamados.seguir)
        assertEquals(1, llamados.confirmar)
    }

    @Test
    fun elDialogoConUnaSolaSerieFaltanteUsaElSingular() {
        mostrar(contenido(confirmandoFinalizar = true, faltan = 1))

        rule.onNodeWithText(
            "Te falta 1 serie de las que planificó tu coach. " +
                "Si finalizás ahora, no vas a poder sumar más series a este entrenamiento.",
        ).assertIsDisplayed()
    }

    @Test
    fun sinNingunaSerieElCuerpoDelDialogoCambia() {
        mostrar(contenido(confirmandoFinalizar = true, hayAlgunaSerie = false, faltan = 11))

        rule.onNodeWithText(
            "Todavía no registraste ninguna serie. Si finalizás ahora, no vas a poder sumar series a este entrenamiento.",
        ).assertIsDisplayed()
    }

    @Test
    fun sinConexionSeAvisaConUnaLineaYNoConUnBannerDeError() {
        mostrar(contenido(sinConexion = true))

        rule.onNodeWithText("Sin conexión. Todo se guarda en tu celular.").assertIsDisplayed()
        rule.onNodeWithText("1. Press de banca plano con barra").assertIsDisplayed()
    }

    @Test
    fun conConexionNoHayLineaDeAviso() {
        mostrar(contenido(sinConexion = false))

        rule.onNodeWithText("Sin conexión. Todo se guarda en tu celular.").assertDoesNotExist()
    }

    @Test
    fun cargandoMuestraElSpinnerYNoHayBotonDelPie() {
        mostrar(SesionUiState.Cargando)

        rule.onNodeWithText("Abriendo tu entrenamiento…").assertIsDisplayed()
        rule.onNodeWithText("Finalizar entrenamiento").assertDoesNotExist()
    }

    @Test
    fun siNoSePuedeAbrirDiceQueNoSePudoYOfreceVolverAHoy() {
        mostrar(SesionUiState.NoDisponible)

        rule.onNodeWithText("No pudimos abrir este entrenamiento").assertIsDisplayed()
        rule.onNodeWithText("Volver a Hoy").assertIsDisplayed().performClick()

        assertEquals(1, llamados.volverAHoy)
    }

    @Test
    fun laFlechaDelTituloVuelveSinFinalizar() {
        mostrar(contenido())

        rule.onNodeWithContentDescription("Volver").performClick()

        assertEquals(1, llamados.volver)
        assertEquals(0, llamados.finalizar)
    }

    @Test
    fun trasGuardarUnaSerieAparecenElAvisoYDeshacerConSuAccionDe48Dp() {
        val deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", numero = 2)
        mostrar(contenido(deshacer = deshacer))
        rule.waitForIdle()

        rule.onNodeWithText("Serie guardada").assertIsDisplayed()
        rule.onNodeWithText("Deshacer").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Deshacer serie 2 de Press de banca plano con barra").assertIsDisplayed()
        // No tapa el botón del pie.
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed()
    }

    @Test
    fun deshacerLlamaALaAccion() {
        val deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", numero = 2)
        mostrar(contenido(deshacer = deshacer))
        rule.waitForIdle()

        rule.onNodeWithText("Deshacer").performClick()
        rule.waitForIdle()

        assertEquals(1, llamados.deshacer)
    }

    @Test
    fun sinSerieParaDeshacerNoHayAviso() {
        mostrar(contenido(deshacer = null))
        rule.waitForIdle()

        rule.onNodeWithText("Serie guardada").assertDoesNotExist()
        rule.onNodeWithText("Deshacer").assertDoesNotExist()
    }

    @Test
    fun cadaGuardadoReemplazaElAvisoAnteriorYSoloQuedaElDeLaUltimaSerie() {
        var deshacer by mutableStateOf<DeshacerDisponible?>(
            DeshacerDisponible("s1", "er-1", "Press de banca plano con barra", numero = 1),
        )
        rule.setContent {
            GlasserTheme {
                Pantalla(contenido(deshacer = deshacer), remember { SnackbarHostState() })
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Deshacer serie 1 de Press de banca plano con barra").assertIsDisplayed()

        deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", numero = 2)
        rule.waitForIdle()

        rule.onAllNodesWithText("Serie guardada").assertCountEquals(1)
        rule.onNodeWithContentDescription("Deshacer serie 2 de Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithContentDescription("Deshacer serie 1 de Press de banca plano con barra").assertDoesNotExist()
    }

    @Test
    fun alSalirDeLaPantallaElAvisoSeDescartaConLaSerieQueOfrecia() {
        var visible by mutableStateOf(true)
        val deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", numero = 2)
        rule.setContent {
            GlasserTheme {
                if (visible) Pantalla(contenido(deshacer = deshacer), remember { SnackbarHostState() })
            }
        }
        rule.waitForIdle()

        visible = false
        rule.waitForIdle()

        assertEquals(listOf("s2"), llamados.descartados)
    }

    @Test
    fun laTarjetaDeLaUltimaSerieOfreceDeshacerComoAccionDeTalkBack() {
        val deshacer = DeshacerDisponible("s2", "er-1", "Press de banca plano con barra", numero = 2)
        mostrar(contenido(deshacer = deshacer))
        rule.waitForIdle()

        // Solo la tarjeta de ese ejercicio la ofrece.
        val conAccion = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        rule.onAllNodes(conAccion).assertCountEquals(1)
        rule.onNodeWithContentDescription("Press de banca plano con barra, ejercicio 1.", substring = true).assertIsDisplayed()
    }

    /** Doce ejercicios: los anteriores a [actual] completos, [actual] en curso y el resto pendientes. */
    private fun docePerezosos(actual: Int): List<EjercicioDeSesion> = (1..12).map { numero ->
        ejercicio(
            numero = numero,
            nombre = "Sentadilla $numero",
            estado = when {
                numero < actual -> EstadoDeEjercicio.COMPLETO
                numero == actual -> EstadoDeEjercicio.ACTUAL
                else -> EstadoDeEjercicio.PENDIENTE
            },
        )
    }

    @Test
    fun alAbrirPorPrimeraVezLaListaVaAlEjercicioActual() {
        mostrar(contenido(ejercicios = docePerezosos(actual = 10), proxima = ProximaSerie("er-10", "Sentadilla 10", 1)))
        rule.waitForIdle()

        rule.onNodeWithText("10. Sentadilla 10").assertIsDisplayed()
        rule.onNodeWithText("1. Sentadilla 1").assertDoesNotExist()
    }

    @Test
    fun alVolverALaPantallaLaListaNoSaltaOtraVezAlEjercicioActual() {
        var visible by mutableStateOf(true)
        rule.setContent {
            GlasserTheme {
                // Como Navigation Compose: al salir se guarda el estado de la pantalla y al volver se restaura.
                val estados = rememberSaveableStateHolder()
                if (visible) {
                    estados.SaveableStateProvider("sesion") {
                        Pantalla(
                            contenido(
                                ejercicios = docePerezosos(actual = 10),
                                proxima = ProximaSerie("er-10", "Sentadilla 10", 1),
                            ),
                            remember { SnackbarHostState() },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("10. Sentadilla 10").assertIsDisplayed()

        // El alumno sube al principio, abre Registrar serie y vuelve.
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        rule.waitForIdle()
        visible = false
        rule.waitForIdle()
        visible = true
        rule.waitForIdle()

        rule.onNodeWithText("1. Sentadilla 1").assertIsDisplayed()
        rule.onNodeWithText("10. Sentadilla 10").assertDoesNotExist()
    }

    @Test
    fun alVolverConUnaSerieParaDeshacerLaListaVaASuTarjetaYLeDaElFoco() {
        val deshacer = DeshacerDisponible("s1", "er-12", "Sentadilla 12", numero = 1)
        mostrar(
            contenido(
                ejercicios = docePerezosos(actual = 1),
                proxima = ProximaSerie("er-1", "Sentadilla 1", 1),
                deshacer = deshacer,
            ),
        )
        rule.waitForIdle()

        // El foco está en la tarjeta del ejercicio guardado y no en el Snackbar.
        rule.onNodeWithContentDescription("Sentadilla 12, ejercicio 12.", substring = true)
            .assertIsDisplayed()
            .assertIsFocused()
        rule.onNodeWithText("Serie guardada").assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpNadaSeCortaYElBotonDelPieSigueVisible() {
        mostrar(contenido(), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("1. Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("Nota: Pausa de un segundo abajo").assertIsDisplayed()
        rule.onNodeWithText("Registrar serie 3").assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        // La lista es perezosa: con fuente grande el final no está compuesto hasta que se llega con el scroll.
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Finalizar entrenamiento"))
        rule.onNodeWithText("Finalizar entrenamiento").assertIsDisplayed()
    }

    @Test
    fun conUnDescansoCorriendoUnaTarjetaChicaArribaVuelveAlCronometro() {
        mostrar(contenido(descanso = DescansoEnSesion(72, siguienteNumero = 3), sinConexion = true))

        rule.onNodeWithText("01:12").assertIsDisplayed()
        val tarjeta = rule.onNodeWithContentDescription("Descanso, quedan unos 1 minuto 20 segundos. Volver al cronómetro")
        tarjeta.assertIsDisplayed().assertAreaTactilDe48dp().performClick()
        assertEquals(1, llamados.cronometro)
        // Va arriba de todo: antes del aviso de sin conexión y de los ejercicios.
        val arribaDeLaTarjeta = tarjeta.fetchSemanticsNode().boundsInRoot.top
        assertTrue(arribaDeLaTarjeta < rule.onNodeWithText("1. Press de banca plano con barra").fetchSemanticsNode().boundsInRoot.top)
        assertTrue(arribaDeLaTarjeta < rule.onNodeWithText("Sin conexión. Todo se guarda en tu celular.").fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun alLlegarACeroLaTarjetaSigueFijaYDiceQueSigueLaSerie() {
        mostrar(contenido(descanso = DescansoEnSesion(0, siguienteNumero = 3, terminado = true)))

        rule.onNodeWithText("Listo, seguí con la serie 3").assertIsDisplayed()
        rule.onNodeWithText("00:00").assertIsDisplayed()
        rule.onNodeWithContentDescription("Descanso terminado, seguí con la serie 3. Volver al cronómetro")
            .assertIsDisplayed()
            .assertAreaTactilDe48dp()
            .performClick()
        assertEquals(1, llamados.cronometro)
    }

    @Test
    fun sinDescansoNoHayTarjeta() {
        mostrar(contenido())

        rule.onNodeWithText("Descanso").assertDoesNotExist()
        rule.onNodeWithContentDescription("Volver al cronómetro", substring = true).assertDoesNotExist()
    }

    @Test
    fun conFuenteAl200ALaTarjetaDeDescansoSeLeeEntera() {
        mostrar(contenido(descanso = DescansoEnSesion(600, siguienteNumero = 3)), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Descanso").assertIsDisplayed()
        rule.onNodeWithText("10:00").assertIsDisplayed()
    }

    // Cambiar un ejercicio y sumar extras (spec 13.3 y 13.10)

    private val reemplazo = ejercicio(1, "Fondos en banco", EstadoDeEjercicio.ACTUAL, planificadas = 4)
        .copy(reemplazaA = "Press de banca plano con barra", ultimaVez = UltimaVezDeEjercicio(4_000, 10))

    private val faceConTresSeries = ExtraDeSesion(
        ejercicioRutinaId = "x-1",
        numero = 4,
        nombre = "Face pull",
        descansoSegundos = 90,
        ultimaVez = UltimaVezDeEjercicio(1_500, 12),
        series = listOf(
            SerieDeSesion(1, 1_500, 12, null, MarcaDeEnvio.NINGUNA),
            SerieDeSesion(2, 1_500, 12, null, MarcaDeEnvio.NINGUNA),
            SerieDeSesion(3, 1_500, 10, null, MarcaDeEnvio.SIN_ENVIAR),
        ),
    )

    @Test
    fun cambiarEjercicioSoloEstaEnLosQueNoTienenSeries() {
        mostrar(contenido())

        // Press tiene dos series y fondos una: solo aperturas, sin series, se puede cambiar.
        rule.onAllNodesWithText("Cambiar ejercicio").assertCountEquals(1)
        rule.onNodeWithContentDescription("Cambiar ejercicio: Aperturas con mancuernas").assertExists()
    }

    @Test
    fun cambiarEjercicioMide48DpNoAbreRegistrarSerieYNombraElEjercicioQueSeQuiereCambiar() {
        mostrar(contenido(ejercicios = listOf(press.copy(series = emptyList()), aperturas)))

        rule.onNodeWithContentDescription("Cambiar ejercicio: Press de banca plano con barra")
            .assertAreaTactilDe48dp()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Aperturas con mancuernas").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("er-1", "er-2"), llamados.cambiar)
        // El botón tiene su propio foco: tocarlo no abre Registrar serie.
        assertTrue(llamados.registrar.isEmpty())
    }

    @Test
    fun laTarjetaNoFusionaElBotonCambiarEjercicioEnSuDescripcion() {
        mostrar(contenido())

        // La tarjeta de aperturas se lee sin el botón y el botón es otro elemento, con su nombre completo.
        rule.onNodeWithContentDescription("Aperturas con mancuernas, ejercicio 2.", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Aperturas con mancuernas")
            .assertHasClickAction()
            .assertIsDisplayed()
    }

    @Test
    fun agregarUnEjercicioEstaAlFinalDeLaListaAntesDeFinalizarYSiempreVisible() {
        mostrar(contenido())

        val agregar = rule.onNodeWithText("Agregar un ejercicio").performScrollTo().assertIsDisplayed()
        agregar.assertHeightIsAtLeast(48.dp).assertAreaTactilDe48dp()
        val limitesAgregar = agregar.fetchSemanticsNode().boundsInRoot
        val ultimaTarjeta = rule.onNodeWithText("3. Fondos en banco").fetchSemanticsNode().boundsInRoot
        val finalizar = rule.onNodeWithText("Finalizar entrenamiento").performScrollTo().fetchSemanticsNode().boundsInRoot
        assertTrue("después de las tarjetas", limitesAgregar.top > ultimaTarjeta.bottom)
        assertTrue("antes de Finalizar entrenamiento", limitesAgregar.bottom <= finalizar.top)

        rule.onNodeWithText("Agregar un ejercicio").performScrollTo().performClick()
        assertEquals(1, llamados.agregar)
    }

    @Test
    fun agregarUnEjercicioSigueVisibleCuandoElPieYaDiceFinalizarEntrenamiento() {
        mostrar(todoHecho)

        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Agregar un ejercicio"))
        rule.onNodeWithText("Agregar un ejercicio").assertIsDisplayed().assertIsEnabled()
        rule.onAllNodesWithText("Finalizar entrenamiento").assertCountEquals(1)
    }

    @Test
    fun mientrasSeFinalizaAgregarYCambiarSiguenEnSuLugarPeroNoSePuedenTocar() {
        mostrar(contenido(finalizando = true, ejercicios = listOf(aperturas)))

        rule.onNodeWithText("Agregar un ejercicio").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Aperturas con mancuernas").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun unReemplazoMuestraElNombreNuevoLoHeredadoYAQuienReemplazaSinNotaNiCargaSugerida() {
        mostrar(contenido(ejercicios = listOf(reemplazo)))

        rule.onNodeWithText("1. Fondos en banco").assertIsDisplayed()
        rule.onNodeWithText("En curso").assertIsDisplayed()
        rule.onNodeWithText("0 de 4 series").assertIsDisplayed()
        rule.onNodeWithText("8-12 repeticiones · descanso 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Reemplaza a Press de banca plano con barra solo en este entrenamiento.").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 40 kg × 10").assertIsDisplayed()
        rule.onNodeWithText("Carga sugerida", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Nota:", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Fondos en banco").assertExists()
    }

    @Test
    fun unReemplazoSeLeeConLoQueReemplazaParaTalkBack() {
        mostrar(contenido(ejercicios = listOf(reemplazo)))

        rule.onNodeWithContentDescription(
            "Fondos en banco, ejercicio 1. Reemplaza a Press de banca plano con barra solo en este entrenamiento. " +
                "0 de 4 series. 8 a 12 repeticiones, descanso 1 minuto 30 segundos. Última vez: 40 kilos por 10.",
        ).assertIsDisplayed()
    }

    @Test
    fun unReemplazoConSeriesSigueDiciendoQueReemplazaPeroYaNoSeCambia() {
        val conSerie = reemplazo.copy(series = listOf(SerieDeSesion(1, 4_000, 10, null, MarcaDeEnvio.NINGUNA)))
        mostrar(contenido(ejercicios = listOf(conSerie)))

        rule.onNodeWithText("Reemplaza a Press de banca plano con barra solo en este entrenamiento.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Fondos en banco").assertDoesNotExist()
    }

    @Test
    fun unExtraEsUnaTarjetaConChipDeTextoConteoDeSeriesYSinProgresoNiEstado() {
        mostrar(contenido(extras = listOf(faceConTresSeries)))

        rule.onNodeWithText("4. Face pull").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Extra").assertIsDisplayed()
        rule.onNodeWithText("3 series").assertIsDisplayed()
        rule.onNodeWithText("Descanso 1 min 30 s").assertIsDisplayed()
        rule.onNodeWithText("Extra de este entrenamiento. No cambia tu rutina.").assertIsDisplayed()
        rule.onNodeWithText("Última vez: 15 kg × 12").assertIsDisplayed()
        rule.onNodeWithText("Serie 1 · 15 kg × 12").assertIsDisplayed()
        rule.onNodeWithText("Serie 3 · 15 kg × 10 · Sin enviar").assertIsDisplayed()
        // No tiene objetivo: ni "x de y" ni "Cambiar ejercicio".
        rule.onNodeWithText("3 de", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Face pull").assertDoesNotExist()
    }

    @Test
    fun unExtraConUnaSolaSerieUsaElSingular() {
        mostrar(contenido(extras = listOf(faceConTresSeries.copy(series = faceConTresSeries.series.take(1)))))

        rule.onNodeWithText("1 serie").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unExtraSeLeeComoExtraConSuDescansoYSusSeriesParaTalkBack() {
        mostrar(contenido(extras = listOf(faceConTresSeries)))

        rule.onNodeWithContentDescription(
            "Face pull, ejercicio 4. 3 series. Descanso 1 minuto 30 segundos. " +
                "Extra de este entrenamiento. No cambia tu rutina. Última vez: 15 kilos por 12. " +
                "Serie 1, 15 kilos por 12. Serie 2, 15 kilos por 12. Serie 3, 15 kilos por 10, sin enviar.",
        ).performScrollTo().assertIsDisplayed()
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Extra")).assertExists()
    }

    @Test
    fun registrarOtraSerieDelExtraMide48DpYAbreRegistrarSerieDeEseExtra() {
        mostrar(contenido(extras = listOf(faceConTresSeries)))

        rule.onNodeWithContentDescription("Registrar otra serie de Face pull")
            .performScrollTo()
            .assertAreaTactilDe48dp()
            .performClick()
        rule.onNodeWithText("4. Face pull").performScrollTo().performClick()

        assertEquals(listOf("x-1", "x-1"), llamados.registrar)
    }

    @Test
    fun unExtraNuncaEsElDestinoDelBotonDelPieNiLoCambiaAFinalizar() {
        mostrar(todoHecho.copy(extras = listOf(faceConTresSeries)))

        rule.onNodeWithText("Finalizar entrenamiento").assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("Registrar serie", substring = true).assertDoesNotExist()
    }

    @Test
    fun alTerminarElDescansoDeUnExtraSinNadaPendienteInvitaASumarOtraSerieOFinalizar() {
        mostrar(contenido(descanso = DescansoEnSesion(0, siguienteNumero = 4, terminado = true, siguienteSinTotal = true)))

        rule.onNodeWithText("Listo, sumá otra serie o finalizá.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Descanso terminado, podés sumar otra serie o finalizar. Volver al cronómetro")
            .assertIsDisplayed()
            .assertAreaTactilDe48dp()
        rule.onNodeWithText("Listo, seguí con la serie", substring = true).assertDoesNotExist()
    }

    @Test
    fun alVolverDelSelectorLaListaVaALaTarjetaCambiadaLeDaElFocoYLoAvisaUnaSolaVez() {
        mostrar(
            contenido(
                ejercicios = docePerezosos(actual = 1),
                proxima = ProximaSerie("er-1", "Sentadilla 1", 1),
                cambiado = EjercicioCambiado("er-12", "Sentadilla 12 original", "Sentadilla 12"),
            ),
        )
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Sentadilla 12, ejercicio 12.", substring = true)
            .assertIsDisplayed()
            .assertIsFocused()
            // El anuncio lo dice la propia tarjeta, como región viva (qué se escucha: a probar con TalkBack).
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Cambiaste Sentadilla 12 original por Sentadilla 12.",
                ),
            )
        assertEquals(1, llamados.cambioAtendido)
    }

    @Test
    fun conFuenteAl200ALosTextosNuevosPasanAVariasLineasYLosBotonesNoSeCortan() {
        mostrar(
            contenido(ejercicios = listOf(reemplazo, aperturas), extras = listOf(faceConTresSeries)),
            fontScale = 2f,
            anchoDp = 320,
        )

        rule.onNodeWithText("Reemplaza a Press de banca plano con barra solo en este entrenamiento.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cambiar ejercicio: Fondos en banco").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Extra de este entrenamiento. No cambia tu rutina."))
        rule.onNodeWithText("Extra de este entrenamiento. No cambia tu rutina.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Registrar otra serie de Face pull").performScrollTo().assertHeightIsAtLeast(48.dp)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Agregar un ejercicio"))
        rule.onNodeWithText("Agregar un ejercicio").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
