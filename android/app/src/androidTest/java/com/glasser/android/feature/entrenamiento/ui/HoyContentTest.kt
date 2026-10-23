package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Hoy: todos sus estados, el indicador de sincronización y el cierre de sesión con confirmación. */
@RunWith(AndroidJUnit4::class)
class HoyContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val conRutina = InicioAlumnoUiState(
        nombre = "Tomás",
        rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
    )

    private fun mostrar(
        state: InicioAlumnoUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onIrAEntrenar: () -> Unit = {},
        onReintentar: () -> Unit = {},
        onCerrarSesion: () -> Unit = {},
        onCancelarCierre: () -> Unit = {},
        onConfirmarCierre: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    HoyContent(
                        state = state,
                        snackbarHostState = SnackbarHostState(),
                        onIrAEntrenar = onIrAEntrenar,
                        onReintentar = onReintentar,
                        onCerrarSesion = onCerrarSesion,
                        onCancelarCierreDeSesion = onCancelarCierre,
                        onConfirmarCierreDeSesion = onConfirmarCierre,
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
    fun conRutinaMuestraSaludoYElDiaQueTocaSinBotonDeEmpezar() {
        mostrar(conRutina)

        rule.onNodeWithText("Hola, Tomás.").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertIsDisplayed()
        rule.onNodeWithText("Te toca").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("4 ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra · 4 x 8-12").assertIsDisplayed()
        rule.onNodeWithText("Aperturas con mancuernas · 3 x 12").assertIsDisplayed()
        rule.onNodeWithText("y 1 más").assertIsDisplayed()
        rule.onNodeWithText("Empezá").assertDoesNotExist()
        rule.onNodeWithText("Continuar").assertDoesNotExist()
    }

    @Test
    fun laTarjetaSeLeeComoUnSoloElementoParaTalkBack() {
        mostrar(conRutina)

        rule.onNodeWithContentDescription(
            "Te toca. Día 1, Pecho y tríceps. 4 ejercicios: Press de banca plano con barra, " +
                "Aperturas con mancuernas, Fondos en banco y 1 más.",
        ).assertIsDisplayed()
    }

    @Test
    fun laBarraInferiorMarcaHoyYLlevaAEntrenar() {
        var fueAEntrenar = 0
        mostrar(conRutina, onIrAEntrenar = { fueAEntrenar++ })

        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 2").assertIsSelected()
        rule.onNodeWithContentDescription("Entrenar, pestaña 2 de 2").performClick()

        assertEquals(1, fueAEntrenar)
    }

    @Test
    fun hastaQueRoomRespondeNoSeDibujaNadaDelContenido() {
        mostrar(InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.Inicializando))

        rule.onNodeWithText("Hola, Tomás.").assertDoesNotExist()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
        rule.onNodeWithText("Buscando tu rutina…").assertDoesNotExist()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
        rule.onNodeWithText("Te toca").assertDoesNotExist()
    }

    @Test
    fun cargandoMuestraLaEsperaSinBotones() {
        mostrar(InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.Cargando))

        rule.onNodeWithText("Buscando tu rutina…").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
    }

    @Test
    fun laEsperaSeAnunciaParaTalkBack() {
        mostrar(InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.Cargando))

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("Buscando tu rutina…"),
        ).assertIsDisplayed()
    }

    @Test
    fun sinRutinaDiceQueElCoachTodaviaNoAsignoUnaYPermiteRevisar() {
        var revisiones = 0
        mostrar(
            InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.SinRutina),
            onReintentar = { revisiones++ },
        )

        rule.onNodeWithText("Tu coach todavía no te asignó una rutina").assertIsDisplayed()
        rule.onNodeWithText("Cuando la arme, la vas a ver acá.").assertIsDisplayed()
        rule.onNodeWithText("Te toca").assertDoesNotExist()
        rule.onNodeWithText("Volver a revisar").performClick()

        assertEquals(1, revisiones)
    }

    @Test
    fun mientrasRevisaElBotonMuestraUnSpinnerYNoSePuedeTocar() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.SinRutina, revisando = true))

        // Con `loading` el botón reemplaza el texto por un spinner y conserva el nombre para TalkBack.
        rule.onNodeWithText("Volver a revisar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Volver a revisar").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun sinConexionYSinRutinaPideConectarseUnaVez() {
        var reintentos = 0
        mostrar(
            InicioAlumnoUiState(rutina = EstadoRutinaAlumno.NuncaDescargadaSinConexion, sinConexion = true),
            onReintentar = { reintentos++ },
        )

        rule.onNodeWithText("Todavía no bajamos tu rutina").assertIsDisplayed()
        rule.onNodeWithText("Conectate una vez para descargarla. Después la vas a poder usar sin conexión.")
            .assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsEnabled().performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun errorAlDescargarOfreceReintentar() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.ErrorDeDescarga))

        rule.onNodeWithText("No pudimos bajar tu rutina").assertIsDisplayed()
        rule.onNodeWithText("Probá de nuevo en un rato.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun sinConexionConRutinaMuestraElContenidoYAvisaPorTextoSinBannerDeError() {
        mostrar(conRutina.copy(sinConexion = true))

        rule.onNodeWithText("Sin conexión. Todo se guarda en tu celular.").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
    }

    @Test
    fun conRegistrosSinEnviarDiceQueHayDatosSinEnviar() {
        mostrar(conRutina.copy(registros = RegistrosSinSincronizar(pendientes = 1, conError = 0)))

        rule.onNodeWithText("Hay datos sin enviar.").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
    }

    @Test
    fun sinConexionYConRegistrosSinEnviarDiceLasDosCosas() {
        mostrar(conRutina.copy(sinConexion = true, registros = RegistrosSinSincronizar(pendientes = 3, conError = 0)))

        rule.onNodeWithText("Sin conexión. Hay datos sin enviar.").assertIsDisplayed()
    }

    @Test
    fun conRegistrosRechazadosMuestraElBannerConLaFraseHonesta() {
        mostrar(conRutina.copy(registros = RegistrosSinSincronizar(pendientes = 0, conError = 2)))

        rule.onNodeWithText(
            "2 registros no se pudieron enviar. Quedaron guardados en tu celular, pero tu coach no los va a ver.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
    }

    @Test
    fun conUnRegistroRechazadoElBannerUsaElSingular() {
        mostrar(conRutina.copy(registros = RegistrosSinSincronizar(pendientes = 0, conError = 1)))

        rule.onNodeWithText(
            "1 registro no se pudo enviar. Quedó guardado en tu celular, pero tu coach no lo va a ver.",
        ).assertIsDisplayed()
    }

    @Test
    fun cerrarSesionDeLaBarraSuperiorPideLaConfirmacion() {
        var pedidos = 0
        mostrar(conRutina, onCerrarSesion = { pedidos++ })

        rule.onNodeWithText("Cerrar sesión").performClick()

        assertEquals(1, pedidos)
    }

    @Test
    fun elDialogoSinPendientesSoloAvisaQueHayQueVolverAIngresar() {
        mostrar(conRutina.copy(confirmandoCierre = true))

        rule.onNodeWithText("¿Cerrar sesión?").assertIsDisplayed()
        rule.onNodeWithText("Vas a tener que volver a ingresar con tu email y tu contraseña.").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsDisplayed()
        rule.onNode(hasText("Cerrar sesión") and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }

    @Test
    fun elDialogoConPendientesDiceQueSeEnvianAlVolverAEntrarConLaMismaCuenta() {
        mostrar(
            conRutina.copy(
                confirmandoCierre = true,
                registros = RegistrosSinSincronizar(pendientes = 3, conError = 0),
            ),
        )

        rule.onNodeWithText(
            "Tenés datos sin enviar. No se pierden: quedan guardados en este celular y se envían " +
                "cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Descartar").assertDoesNotExist()
    }

    @Test
    fun elDialogoSinConexionAvisaQueVolverAEntrarNecesitaRed() {
        mostrar(conRutina.copy(confirmandoCierre = true, cierreSinConexion = true))

        rule.onNodeWithText(
            "Estás sin conexión. Para volver a entrar vas a necesitar conexión y, hasta entonces, no vas a poder entrenar.",
        ).assertIsDisplayed()
    }

    @Test
    fun elParrafoSinConexionDelDialogoSaleDeLaConsultaAlAbrirYNoDeLaFilaDeSincronizacion() {
        mostrar(conRutina.copy(confirmandoCierre = true, sinConexion = true, cierreSinConexion = false))

        rule.onNodeWithText(
            "Estás sin conexión. Para volver a entrar vas a necesitar conexión y, hasta entonces, no vas a poder entrenar.",
        ).assertDoesNotExist()
    }

    @Test
    fun cancelarYConfirmarLlamanASuCallback() {
        var cancelados = 0
        var confirmados = 0
        mostrar(
            conRutina.copy(confirmandoCierre = true),
            onCancelarCierre = { cancelados++ },
            onConfirmarCierre = { confirmados++ },
        )

        rule.onNodeWithText("Cancelar").performClick()
        rule.onNode(hasText("Cerrar sesión") and hasAnyAncestor(isDialog())).performClick()

        assertEquals(1, cancelados)
        assertEquals(1, confirmados)
    }

    @Test
    fun conFuenteAl200ElContenidoSigueVisible() {
        mostrar(conRutina, fontScale = 2f)

        rule.onNodeWithText("Hola, Tomás.").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ACientoVeinteDpElTituloNoSeParteYCerrarSesionPasaAlFinalDelContenido() {
        var pedidos = 0
        mostrar(conRutina, fontScale = 2f, anchoDp = 320, onCerrarSesion = { pedidos++ })

        val titulo = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText("Hoy")
        val resultados = mutableListOf<TextLayoutResult>()
        rule.onNode(titulo).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
            ?.invoke(resultados)
        assertEquals(1, resultados.single().lineCount)

        // Una sola vez: ya no está en la barra y se llega a él al final del scroll.
        rule.onNodeWithText("Cerrar sesión").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, pedidos)
    }

    @Test
    fun conFuenteAl200SinRutinaCerrarSesionQuedaAlcanzable() {
        var pedidos = 0
        mostrar(
            InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.SinRutina),
            fontScale = 2f,
            anchoDp = 320,
            onCerrarSesion = { pedidos++ },
        )

        rule.onNodeWithText("Volver a revisar").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cerrar sesión").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, pedidos)
    }
}
