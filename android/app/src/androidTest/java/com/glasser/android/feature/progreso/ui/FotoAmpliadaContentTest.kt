package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La foto ampliada y la grilla completa: el estado de subida, la foto que se baja bajo demanda, el borrado con confirmación
 * y los botones de anterior y siguiente (docs/diseno/progreso.md 4.4 y 6.4).
 */
@RunWith(AndroidJUnit4::class)
class FotoAmpliadaContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val hoy = LocalDate.of(2026, 10, 30)

    private fun foto(id: String, dias: Long, estado: EstadoDeFoto = EstadoDeFoto.SUBIDA, ruta: String? = "/progreso/$id.jpg") =
        FotoDeProgreso(id, hoy.minusDays(dias), Instant.EPOCH, ruta, estado)

    private val dosFotos = listOf(foto("f0", 0), foto("f1", 1))

    private fun mostrar(
        fotos: List<FotoDeProgreso>? = dosFotos,
        fotoIdInicial: String = "f0",
        descargas: Map<String, EstadoDeDescarga> = emptyMap(),
        borrando: Boolean = false,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onAtras: () -> Unit = {},
        onDescargar: (String) -> Unit = {},
        onBorrar: (String) -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    FotoAmpliadaContent(
                        fotos = fotos,
                        fotoIdInicial = fotoIdInicial,
                        descargas = descargas,
                        borrando = borrando,
                        snackbarHostState = SnackbarHostState(),
                        onAtras = onAtras,
                        onDescargar = onDescargar,
                        onBorrar = onBorrar,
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
    fun laFotoSeDescribeConLaFechaYSuLugarEnLaLista() {
        mostrar()

        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026, 1 de 2").assertIsDisplayed()
        rule.onNodeWithText("30 de octubre de 2026").assertIsDisplayed()
    }

    @Test
    fun conUnaFotoSubidaElEstadoDiceSubida() {
        mostrar()

        rule.onNodeWithText("Subida").assertIsDisplayed()
    }

    @Test
    fun conUnaFotoSinEnviarElEstadoDiceQueSeSubeCuandoVuelvaLaConexion() {
        mostrar(listOf(foto("f0", 0, EstadoDeFoto.PENDIENTE_DE_SUBIDA)))

        rule.onNodeWithText("Se sube cuando vuelva la conexión").assertIsDisplayed()
    }

    @Test
    fun conUnaFotoRechazadaElEstadoDiceQueNoSePudoEnviarYSePuedeBorrar() {
        mostrar(listOf(foto("f0", 0, EstadoDeFoto.ERROR)))

        rule.onNodeWithText("No se pudo enviar").assertIsDisplayed()
        rule.onNodeWithContentDescription("Borrar foto").assertIsEnabled()
    }

    @Test
    fun laFotoQueNoEstaEnElCelularSeBajaAlAbrirla() {
        val pedidas = mutableListOf<String>()
        mostrar(listOf(foto("f0", 0, ruta = null)), onDescargar = { pedidas += it })

        rule.onNodeWithText("Descargando la foto…").assertIsDisplayed()
        assertEquals(listOf("f0"), pedidas)
    }

    @Test
    fun siLaDescargaFallaDiceQueNoSePudoMostrarYSePuedeReintentar() {
        val pedidas = mutableListOf<String>()
        mostrar(
            listOf(foto("f0", 0, ruta = null)),
            descargas = mapOf("f0" to EstadoDeDescarga.ERROR),
            onDescargar = { pedidas += it },
        )

        rule.onNodeWithText("No pudimos mostrar la foto").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("f0"), pedidas)
    }

    @Test
    fun borrarPideConfirmacionConCancelarComoFocoYNoBorraAntes() {
        val borradas = mutableListOf<String>()
        mostrar(onBorrar = { borradas += it })

        rule.onNodeWithContentDescription("Borrar foto").assertAreaTactilDe48dp().performClick()

        rule.onNodeWithText("¿Borrar esta foto?").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsFocused()
        assertEquals(emptyList<String>(), borradas)

        rule.onNodeWithText("Borrar").performClick()

        assertEquals(listOf("f0"), borradas)
    }

    @Test
    fun cancelarElBorradoNoBorraNada() {
        val borradas = mutableListOf<String>()
        mostrar(onBorrar = { borradas += it })

        rule.onNodeWithContentDescription("Borrar foto").performClick()
        rule.onNodeWithText("Cancelar").performClick()

        rule.onNode(isDialog()).assertDoesNotExist()
        assertEquals(emptyList<String>(), borradas)
    }

    @Test
    fun mientrasSeBorraElIconoDeBorrarNoResponde() {
        mostrar(borrando = true)

        rule.onNodeWithContentDescription("Borrar foto").assertIsNotEnabled()
    }

    @Test
    fun anteriorYSiguienteRespetanLosExtremosYMidenAlMenos48dp() {
        mostrar()

        rule.onNodeWithContentDescription("Foto anterior").assertIsNotEnabled().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Foto siguiente").assertIsEnabled().assertAreaTactilDe48dp().performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Foto anterior").assertIsEnabled()
        rule.onNodeWithContentDescription("Foto siguiente").assertIsNotEnabled()
        rule.onNodeWithText("29 de octubre de 2026").assertIsDisplayed()
    }

    @Test
    fun atrasVuelveALaPantallaAnterior() {
        var atras = 0
        mostrar(onAtras = { atras++ })

        rule.onNodeWithContentDescription("Volver").assertAreaTactilDe48dp().performClick()

        assertEquals(1, atras)
    }

    @Test
    fun conFuenteAl200ATresientosVeinteDpLosControlesSiguenAlcanzables() {
        mostrar(fontScale = 2f, anchoDp = 320)

        rule.onNodeWithContentDescription("Borrar foto").assertIsDisplayed()
        rule.onNodeWithContentDescription("Foto siguiente").assertIsDisplayed()
        rule.onNodeWithText("Subida").assertIsDisplayed()
    }

    @Test
    fun sinRedYSinArchivoLocalDiceLaCausaYSePuedeReintentar() {
        val pedidas = mutableListOf<String>()
        mostrar(
            listOf(foto("f0", 0, ruta = null)),
            descargas = mapOf("f0" to EstadoDeDescarga.SIN_CONEXION),
            onDescargar = { pedidas += it },
        )

        rule.onNodeWithText("Para ver esta foto necesitás conexión.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(listOf("f0"), pedidas)
    }

    @Test
    fun laGrillaSinFotosDiceQueTodaviaNoHay() {
        rule.setContent { GlasserTheme { FotosContent(fotos = emptyList(), onAtras = {}, onAbrirFoto = {}) } }

        rule.onNodeWithText("Todavía no tenés fotos").assertIsDisplayed()
    }

    @Test
    fun laGrillaCompletaMuestraTodasLasMiniaturasConSuFechaYElAvisoDeSalud() {
        val abiertas = mutableListOf<String>()
        rule.setContent {
            GlasserTheme {
                FotosContent(fotos = dosFotos, onAtras = {}, onAbrirFoto = { abiertas += it })
            }
        }

        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026").assertAreaTactilDe48dp().performClick()
        rule.onNodeWithContentDescription("Foto del 29 de octubre de 2026").assertIsDisplayed()
        rule.onNodeWithText("Tus fotos y tu peso son datos de salud. Solo los ven vos y tu coach.").assertIsDisplayed()

        assertEquals(listOf("f0"), abiertas)
    }
}
