package com.glasser.android.feature.perfil.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Perfil: las tres acciones, los estados de exportar y los diálogos de cerrar sesión y de eliminar la cuenta. */
@RunWith(AndroidJUnit4::class)
class PerfilContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val base = PerfilUiState(nombre = "Tomás Medina", email = "tomas@mail.com")

    private fun envio(series: Int = 0, otras: Boolean = false) =
        EstadoDeEnvio(seriesSinEnviar = series, hayOtrasOperacionesSinEnviar = otras, seriesRechazadas = 0)

    private fun mostrar(
        state: PerfilUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onIrAHoy: () -> Unit = {},
        onExportar: () -> Unit = {},
        onCerrarSesion: () -> Unit = {},
        onCancelarCierre: () -> Unit = {},
        onConfirmarCierre: () -> Unit = {},
        onEliminarCuenta: () -> Unit = {},
        onCancelarEliminacion: () -> Unit = {},
        onConfirmarEliminacion: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    PerfilContent(
                        state = state,
                        snackbarHostState = SnackbarHostState(),
                        onIrAHoy = onIrAHoy,
                        onIrAEntrenar = {},
                        onIrANutricion = {},
                        onIrAProgreso = {},
                        onExportar = onExportar,
                        onCerrarSesion = onCerrarSesion,
                        onCancelarCierreDeSesion = onCancelarCierre,
                        onConfirmarCierreDeSesion = onConfirmarCierre,
                        onEliminarCuenta = onEliminarCuenta,
                        onCancelarEliminacion = onCancelarEliminacion,
                        onConfirmarEliminacion = onConfirmarEliminacion,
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

    private val destructivo = hasContentDescription("Eliminar mi cuenta y todos mis datos para siempre") and
        hasAnyAncestor(isDialog())

    // --- Pantalla ---

    @Test
    fun muestraElNombreElEmailYLasTresAccionesEnOrden() {
        mostrar(base)

        rule.onNodeWithText("Tomás Medina").assertIsDisplayed()
        rule.onNodeWithText("tomas@mail.com").assertIsDisplayed()
        val arriba = listOf("Exportar mis datos", "Cerrar sesión", "Eliminar mi cuenta")
            .map { rule.onNodeWithText(it).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(arriba.sorted(), arriba)
    }

    @Test
    fun sinNombreNiEmailSoloSeVenLasFilas() {
        mostrar(PerfilUiState())

        rule.onNodeWithText("tomas@mail.com").assertDoesNotExist()
        rule.onNodeWithText("Exportar mis datos").assertIsDisplayed()
    }

    @Test
    fun lasFilasTienenAreaTactilDe48dpYEliminarEsElBotonDestructivoAlFinal() {
        mostrar(base)

        rule.onNodeWithText("Exportar mis datos").assertAreaTactilDe48dp()
        rule.onNodeWithText("Cerrar sesión").assertAreaTactilDe48dp()
        rule.onNodeWithText("Eliminar mi cuenta").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithText("Borra tu cuenta y tus datos para siempre.").assertIsDisplayed()
    }

    @Test
    fun cadaFilaLlamaASuCallback() {
        var exportar = 0
        var cerrar = 0
        var eliminar = 0
        mostrar(
            base,
            onExportar = { exportar++ },
            onCerrarSesion = { cerrar++ },
            onEliminarCuenta = { eliminar++ },
        )

        rule.onNodeWithText("Exportar mis datos").performClick()
        rule.onNodeWithText("Cerrar sesión").performClick()
        rule.onNodeWithText("Eliminar mi cuenta").performClick()

        assertEquals(1, exportar)
        assertEquals(1, cerrar)
        assertEquals(1, eliminar)
    }

    @Test
    fun laBarraTieneCincoPestanasYPerfilEstaSeleccionada() {
        var hoy = 0
        mostrar(base, onIrAHoy = { hoy++ })

        rule.onNodeWithContentDescription("Perfil, pestaña 5 de 5").assertIsSelected()
        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 5").performClick()

        assertEquals(1, hoy)
    }

    // --- Exportar ---

    @Test
    fun conRegistrosSinEnviarLaFilaDeExportarLoAclara() {
        mostrar(base.copy(envio = envio(series = 2)))

        rule.onNodeWithText("Los registros sin enviar no se incluyen hasta que se sincronicen.").assertIsDisplayed()
    }

    @Test
    fun sinRegistrosSinEnviarNoHayNota() {
        mostrar(base)

        rule.onNodeWithText("Los registros sin enviar no se incluyen hasta que se sincronicen.").assertDoesNotExist()
    }

    @Test
    fun mientrasPreparaLaFilaDiceCargandoYLasTresFilasQuedanDeshabilitadas() {
        mostrar(base.copy(exportacion = EstadoDeExportacion.Preparando))

        rule.onNodeWithText("Preparando tus datos…").assertIsDisplayed()
        rule.onNodeWithText("Cerrar sesión").assertIsNotEnabled()
        rule.onNodeWithText("Eliminar mi cuenta").assertIsNotEnabled()
    }

    @Test
    fun conErrorMuestraElBannerConReintentar() {
        var exportar = 0
        mostrar(base.copy(exportacion = EstadoDeExportacion.ConError), onExportar = { exportar++ })

        rule.onNodeWithText("No pudimos preparar tus datos. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Cerrar sesión").assertIsEnabled()
        rule.onNodeWithText("Reintentar").assertAreaTactilDe48dp().performClick()

        assertEquals(1, exportar)
    }

    @Test
    fun sinConexionMuestraElAvisoConReintentar() {
        mostrar(base.copy(exportacion = EstadoDeExportacion.SinConexion))

        rule.onNodeWithText("Necesitás conexión para exportar tus datos. Conectate y probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    // --- Cerrar sesión ---

    @Test
    fun elDialogoDeCerrarSesionSinPendientesSoloAvisaQueHayQueVolverAIngresar() {
        mostrar(base.copy(cierre = EstadoDeCierre.Preguntando(sinConexion = false)))

        rule.onNodeWithText("¿Cerrar sesión?").assertIsDisplayed()
        rule.onNodeWithText("Vas a tener que volver a ingresar con tu email y tu contraseña.").assertIsDisplayed()
        rule.onNodeWithText("registros sin enviar", substring = true).assertDoesNotExist()
    }

    @Test
    fun elDialogoDeCerrarSesionDiceQueLosRegistrosSinEnviarSeConservan() {
        mostrar(base.copy(cierre = EstadoDeCierre.Preguntando(sinConexion = false), envio = envio(series = 3)))

        rule.onNodeWithText("Tenés 3 registros sin enviar. No se pierden", substring = true).assertIsDisplayed()
    }

    @Test
    fun elDialogoDeCerrarSesionConSoloOperacionesNoDiceUnNumero() {
        mostrar(base.copy(cierre = EstadoDeCierre.Preguntando(sinConexion = false), envio = envio(otras = true)))

        rule.onNodeWithText("Tenés datos de tu entrenamiento sin enviar. No se pierden", substring = true).assertIsDisplayed()
    }

    @Test
    fun elDialogoDeCerrarSesionAvisaSinConexionYEntrenamientoEnCurso() {
        mostrar(
            base.copy(cierre = EstadoDeCierre.Preguntando(sinConexion = true), hayEntrenamientoEnCurso = true),
        )

        rule.onNodeWithText("Estás sin conexión. Para volver a entrar", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Tenés un entrenamiento sin terminar", substring = true).assertIsDisplayed()
    }

    @Test
    fun cancelarYConfirmarElCierreLlamanASuCallback() {
        var cancelados = 0
        var confirmados = 0
        mostrar(
            base.copy(cierre = EstadoDeCierre.Preguntando(sinConexion = false)),
            onCancelarCierre = { cancelados++ },
            onConfirmarCierre = { confirmados++ },
        )

        rule.onNodeWithText("Cancelar").performClick()
        rule.onNode(hasText("Cerrar sesión") and hasAnyAncestor(isDialog())).performClick()

        assertEquals(1, cancelados)
        assertEquals(1, confirmados)
    }

    // --- Eliminar la cuenta ---

    private fun abierta(
        sinConexion: Boolean = false,
        eliminando: Boolean = false,
        error: ErrorAlEliminar? = null,
        envio: EstadoDeEnvio = EstadoDeEnvio.TODO_ENVIADO,
    ) = base.copy(
        eliminacion = EstadoDeEliminacion.Abierta(sinConexion = sinConexion, eliminando = eliminando, error = error),
        envio = envio,
    )

    @Test
    fun elDialogoDeEliminarListaLasCincoCategoriasComoLista() {
        mostrar(abierta())

        rule.onNodeWithText("¿Eliminar tu cuenta?").assertIsDisplayed()
        listOf(
            "Tus entrenamientos y series",
            "Tus comidas",
            "Tu peso y tus fotos de progreso",
            "Tu rutina y tu plan de alimentación",
            "Tus restricciones de salud",
        ).forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithText("Tu coach deja de ver tus datos", substring = true).assertIsDisplayed()
        rule.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.CollectionInfo,
                CollectionInfo(rowCount = 5, columnCount = 1),
            ),
        ).assertExists()
    }

    @Test
    fun cancelarTieneElFocoInicialYCierraSinConfirmar() {
        var cancelados = 0
        var confirmados = 0
        mostrar(abierta(), onCancelarEliminacion = { cancelados++ }, onConfirmarEliminacion = { confirmados++ })

        rule.onNodeWithText("Cancelar").assertIsFocused().assertAreaTactilDe48dp().performClick()

        assertEquals(1, cancelados)
        assertEquals(0, confirmados)
    }

    @Test
    fun elBotonDestructivoEstaVisibleLeeSuDescripcionLargaYConfirma() {
        var confirmados = 0
        mostrar(abierta(), onConfirmarEliminacion = { confirmados++ })

        rule.onNode(destructivo).assertIsDisplayed().assertAreaTactilDe48dp().performClick()

        assertEquals(1, confirmados)
    }

    @Test
    fun conVariosRegistrosSinEnviarElDialogoDiceCuantosSePierden() {
        mostrar(abierta(envio = envio(series = 3)))

        rule.onNodeWithText("Tenés 3 registros sin enviar en este celular. Si eliminás tu cuenta, se pierden.").assertIsDisplayed()
    }

    @Test
    fun conUnRegistroSinEnviarUsaElSingular() {
        mostrar(abierta(envio = envio(series = 1)))

        rule.onNodeWithText("Tenés 1 registro sin enviar en este celular. Si eliminás tu cuenta, se pierde.").assertIsDisplayed()
    }

    @Test
    fun sinRegistrosSinEnviarNoHayAvisoDePendientes() {
        mostrar(abierta())

        rule.onNodeWithText("sin enviar", substring = true).assertDoesNotExist()
    }

    @Test
    fun conSoloOperacionesSinEnviarElAvisoNoDiceQueSeConservan() {
        mostrar(abierta(envio = envio(otras = true)))

        rule.onNodeWithText("Si eliminás tu cuenta, se pierden.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("No se pierden", substring = true).assertDoesNotExist()
    }

    @Test
    fun sinConexionAlAbrirAgregaElParrafoPeroElBotonSigueActivo() {
        mostrar(abierta(sinConexion = true))

        rule.onNodeWithText("Estás sin conexión. Para eliminar tu cuenta necesitás conexión.").assertIsDisplayed()
        rule.onNode(destructivo).assertIsEnabled()
    }

    @Test
    fun mientrasEliminaDiceEliminandoYDeshabilitaLosBotones() {
        mostrar(abierta(eliminando = true))

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("Eliminando tu cuenta…"),
        ).assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsNotEnabled()
        rule.onNode(destructivo).assertIsNotEnabled()
    }

    @Test
    fun conErrorElDialogoSigueAbiertoConElMotivoYLosBotonesActivos() {
        mostrar(abierta(error = ErrorAlEliminar.Otro))

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive) and
                hasText("No pudimos eliminar tu cuenta. No se borró nada. Probá de nuevo."),
        ).assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsEnabled()
        rule.onNode(destructivo).assertIsEnabled()
    }

    @Test
    fun sinConexionAlConfirmarMuestraElTextoDeConexion() {
        mostrar(abierta(error = ErrorAlEliminar.SinConexion))

        rule.onNodeWithText("Sin conexión no podemos eliminar tu cuenta. No se borró nada. Conectate y probá de nuevo.")
            .assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ElDialogoSeAlcanzaYLosBotonesTienenAreaTactil() {
        mostrar(abierta(sinConexion = true, error = ErrorAlEliminar.Otro, envio = envio(series = 3)), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Estás sin conexión. Para eliminar tu cuenta necesitás conexión.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNode(destructivo).assertIsDisplayed().assertAreaTactilDe48dp()
    }

    @Test
    fun conFuenteAl200LasFilasSeAlcanzanYNingunTextoSeCorta() {
        mostrar(base, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Exportar mis datos").assertIsDisplayed()
        rule.onNodeWithText("Eliminar mi cuenta").performScrollTo().assertIsDisplayed().assertAreaTactilDe48dp()
    }
}
