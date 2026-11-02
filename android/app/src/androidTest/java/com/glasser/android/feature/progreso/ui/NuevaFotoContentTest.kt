package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.progreso.domain.LimitesProgreso
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Nueva foto: la cámara, el permiso (primera vez, denegado con y sin "no volver a preguntar"), la salida a la galería y la
 * vista previa con sus errores (docs/diseno/progreso.md 6.3 y 10).
 */
@RunWith(AndroidJUnit4::class)
class NuevaFotoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val hoy = LocalDate.of(2026, 10, 30)
    private val enLaCamara = NuevaFotoUiState(hoy = hoy)
    private val enLaVistaPrevia = NuevaFotoUiState(hoy = hoy, foto = "content://progreso/foto")

    private fun mostrar(
        state: NuevaFotoUiState = enLaCamara,
        permiso: PermisoDeCamara = PermisoDeCamara.CONCEDIDO,
        errorDeCamara: Boolean = false,
        puedeGirar: Boolean = true,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onCerrar: () -> Unit = {},
        onGaleria: () -> Unit = {},
        onDisparar: () -> Unit = {},
        onGirar: () -> Unit = {},
        onPedirPermiso: () -> Unit = {},
        onAbrirAjustes: () -> Unit = {},
        onReintentarCamara: () -> Unit = {},
        onUsar: () -> Unit = {},
        onSacarOtra: () -> Unit = {},
        onRevisarConsentimiento: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    NuevaFotoContent(
                        state = state,
                        permiso = permiso,
                        errorDeCamara = errorDeCamara,
                        puedeGirar = puedeGirar,
                        vistaPrevia = {},
                        onCerrar = onCerrar,
                        onGaleria = onGaleria,
                        onDisparar = onDisparar,
                        onGirar = onGirar,
                        onPedirPermiso = onPedirPermiso,
                        onAbrirAjustes = onAbrirAjustes,
                        onReintentarCamara = onReintentarCamara,
                        onUsar = onUsar,
                        onSacarOtra = onSacarOtra,
                        onRevisarConsentimiento = onRevisarConsentimiento,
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

    // region Cámara

    @Test
    fun conPermisoLaCamaraTieneDisparadorGaleriaYGirar() {
        val llamados = mutableListOf<String>()
        mostrar(
            onDisparar = { llamados += "disparar" },
            onGaleria = { llamados += "galeria" },
            onGirar = { llamados += "girar" },
            onCerrar = { llamados += "cerrar" },
        )

        rule.onNodeWithContentDescription("Sacar foto").assertIsDisplayed().performClick()
        rule.onNodeWithContentDescription("Elegir de la galería").performClick()
        rule.onNodeWithContentDescription("Girar cámara").performClick()
        rule.onNodeWithContentDescription("Cerrar").performClick()

        assertEquals(listOf("disparar", "galeria", "girar", "cerrar"), llamados)
    }

    @Test
    fun elDisparadorMideAlMenos72dpYLosDemasControles48dp() {
        mostrar()

        rule.onNodeWithContentDescription("Sacar foto").assertWidthIsAtLeast(72.dp).assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Elegir de la galería").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Girar cámara").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Cerrar").assertAreaTactilDe48dp()
    }

    @Test
    fun sinCamaraFrontalNoHayBotonDeGirar() {
        mostrar(puedeGirar = false)

        rule.onNodeWithContentDescription("Girar cámara").assertDoesNotExist()
        rule.onNodeWithContentDescription("Sacar foto").assertIsDisplayed()
    }

    // endregion

    // region Permiso

    @Test
    fun laPrimeraVezExplicaParaQueSeUsaLaCamaraAntesDelDialogoDelSistema() {
        val llamados = mutableListOf<String>()
        mostrar(
            permiso = PermisoDeCamara.SIN_PEDIR,
            onPedirPermiso = { llamados += "pedir" },
            onGaleria = { llamados += "galeria" },
        )

        rule.onNodeWithText("Para sacar la foto necesitamos usar la cámara.").assertIsDisplayed()
        rule.onNodeWithText("Continuar").assertAreaTactilDe48dp().performClick()
        rule.onNodeWithText("Elegir de la galería").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("pedir", "galeria"), llamados)
    }

    @Test
    fun conPermisoDenegadoSePuedeVolverAPedirOElegirDeLaGaleriaPeroNoHayAjustes() {
        val llamados = mutableListOf<String>()
        mostrar(
            permiso = PermisoDeCamara.DENEGADO,
            onPedirPermiso = { llamados += "pedir" },
            onGaleria = { llamados += "galeria" },
            onAbrirAjustes = { llamados += "ajustes" },
        )

        rule.onNodeWithText("Sin permiso de cámara no podemos sacar la foto. Podés darlo o elegir una foto de tu galería.").assertIsDisplayed()
        rule.onNodeWithText("Abrir ajustes").assertDoesNotExist()
        rule.onNodeWithText("Dar permiso").performClick()
        rule.onNodeWithText("Elegir de la galería").performClick()

        assertEquals(listOf("pedir", "galeria"), llamados)
    }

    @Test
    fun conNoVolverAPreguntarOfreceAbrirAjustesYLaGaleria() {
        val llamados = mutableListOf<String>()
        mostrar(
            permiso = PermisoDeCamara.BLOQUEADO,
            onPedirPermiso = { llamados += "pedir" },
            onGaleria = { llamados += "galeria" },
            onAbrirAjustes = { llamados += "ajustes" },
        )

        rule.onNodeWithText(
            "Desactivaste el permiso de cámara. Para usarla, activalo en los ajustes de Glasser. También podés elegir una foto de tu galería.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Dar permiso").assertDoesNotExist()
        rule.onNodeWithText("Abrir ajustes").assertAreaTactilDe48dp().performClick()
        rule.onNodeWithText("Elegir de la galería").performClick()

        assertEquals(listOf("ajustes", "galeria"), llamados)
    }

    @Test
    fun enUnEquipoSinCamaraLaGaleriaEsElUnicoCamino() {
        var galerias = 0
        mostrar(permiso = PermisoDeCamara.SIN_CAMARA, onGaleria = { galerias++ })

        rule.onNodeWithText("Este celular no tiene cámara. Podés elegir una foto de tu galería.").assertIsDisplayed()
        rule.onNodeWithText("Dar permiso").assertDoesNotExist()
        rule.onNodeWithText("Abrir ajustes").assertDoesNotExist()
        rule.onNodeWithText("Elegir de la galería").performClick()

        assertEquals(1, galerias)
    }

    @Test
    fun unErrorDeLaCamaraMuestraElBannerConLaSalidaALaGaleriaYReintentar() {
        val llamados = mutableListOf<String>()
        mostrar(errorDeCamara = true, onGaleria = { llamados += "galeria" }, onReintentarCamara = { llamados += "reintentar" })

        rule.onNodeWithText("No pudimos abrir la cámara. Probá de nuevo o elegí una foto de tu galería.").assertIsDisplayed()
        rule.onNodeWithText("Elegir de la galería").performClick()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(listOf("galeria", "reintentar"), llamados)
    }

    @Test
    fun sinConsentimientoNoHayCamaraNiGaleriaSoloElAvisoYRevisar() {
        val llamados = mutableListOf<String>()
        mostrar(
            state = enLaCamara.copy(sinConsentimiento = true),
            onGaleria = { llamados += "galeria" },
            onDisparar = { llamados += "disparar" },
            onRevisarConsentimiento = { llamados += "revisar" },
        )

        rule.onNodeWithText("Necesitamos tu consentimiento").assertIsDisplayed()
        rule.onNodeWithContentDescription("Sacar foto").assertDoesNotExist()
        rule.onNodeWithContentDescription("Elegir de la galería").assertDoesNotExist()
        rule.onNodeWithText("Elegir de la galería").assertDoesNotExist()
        rule.onNodeWithText("Revisar consentimiento").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("revisar"), llamados)
    }

    // endregion

    // region Vista previa

    @Test
    fun laVistaPreviaMuestraLaFechaElAvisoDeSaludYLasDosAcciones() {
        val llamados = mutableListOf<String>()
        mostrar(enLaVistaPrevia, onUsar = { llamados += "usar" }, onSacarOtra = { llamados += "otra" })

        rule.onNodeWithText("Revisá tu foto").assertIsDisplayed()
        rule.onNodeWithText("Fecha: ", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Esta foto es un dato de salud. Solo la ven vos y tu coach.").assertIsDisplayed()
        rule.onNodeWithText("Usar esta foto").assertIsEnabled().assertAreaTactilDe48dp().performClick()
        rule.onNodeWithText("Sacar otra").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("usar", "otra"), llamados)
    }


    @Test
    fun mientrasSePreparaLaFotoElBotonDiceQueEstaPreparandoYNoResponde() {
        mostrar(enLaVistaPrevia.copy(guardando = true))

        rule.onNodeWithText("Preparando foto…").assertIsDisplayed().assertIsNotEnabled()
        rule.onNodeWithText("Sacar otra").assertIsNotEnabled()
    }

    @Test
    fun conCienFotosElBannerLoDiceYUsarQuedaDeshabilitado() {
        mostrar(enLaVistaPrevia.copy(fotosGuardadas = LimitesProgreso.FOTOS_MAX))

        rule.onNodeWithText("Llegaste al máximo de 100 fotos. Borrá alguna para sumar otra.").assertIsDisplayed()
        rule.onNodeWithText("Usar esta foto").assertIsNotEnabled()
        rule.onNodeWithText("Sacar otra").assertIsEnabled()
    }

    @Test
    fun unaFotoMuyPesadaDiceQueSeProbeConOtra() = unErrorDeGuardadoSeMuestraYSePuedeReintentar(
        ErrorDeFoto.DEMASIADO_PESADA,
        "La foto es muy pesada. Probá con otra.",
    )

    @Test
    fun sinEspacioEnElCelularLoDice() = unErrorDeGuardadoSeMuestraYSePuedeReintentar(
        ErrorDeFoto.SIN_ESPACIO,
        "No pudimos guardar la foto: tu celular no tiene espacio.",
    )

    @Test
    fun unaImagenIlegibleDiceQueSeProbeConOtra() = unErrorDeGuardadoSeMuestraYSePuedeReintentar(
        ErrorDeFoto.ILEGIBLE,
        "No pudimos leer esa foto. Probá con otra.",
    )

    @Test
    fun otroErrorDeGuardadoDiceQueSeProbeDeNuevo() = unErrorDeGuardadoSeMuestraYSePuedeReintentar(
        ErrorDeFoto.NO_SE_PUDO_GUARDAR,
        "No pudimos guardar la foto. Probá de nuevo.",
    )

    private fun unErrorDeGuardadoSeMuestraYSePuedeReintentar(error: ErrorDeFoto, texto: String) {
        mostrar(enLaVistaPrevia.copy(error = error))

        rule.onNodeWithText(texto).assertIsDisplayed()
        rule.onNodeWithText("Usar esta foto").assertIsEnabled()
    }

    @Test
    fun conFuenteAl200ATresientosVeinteDpLosBotonesDeLaVistaPreviaSiguenAlcanzables() {
        var usadas = 0
        mostrar(enLaVistaPrevia, fontScale = 2f, anchoDp = 320, onUsar = { usadas++ })

        rule.onNodeWithText("Esta foto es un dato de salud. Solo la ven vos y tu coach.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Usar esta foto").assertIsDisplayed().performClick()
        rule.onNodeWithText("Sacar otra").assertIsDisplayed()

        assertEquals(1, usadas)
    }

    @Test
    fun conFuenteAl200ElPanelDePermisoNoCortaNingunBoton() {
        mostrar(permiso = PermisoDeCamara.BLOQUEADO, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Abrir ajustes").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Elegir de la galería").performScrollTo().assertIsDisplayed()
    }

    // endregion
}
