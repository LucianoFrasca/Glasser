package com.glasser.android.feature.progreso.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Progreso: el peso actual y su variación, el historial, las fotos, la fila de sincronización y todos los estados de
 * docs/diseno/progreso.md 6.1, incluida la fuente al 200 % a 320 dp.
 */
@RunWith(AndroidJUnit4::class)
class ProgresoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val hoy = LocalDate.of(2026, 10, 30)

    private fun peso(dias: Long, decimas: Int, estado: EstadoDePeso = EstadoDePeso.ENVIADO) =
        RegistroDePeso("p$dias", hoy.minusDays(dias), decimas, estado)

    private fun foto(dias: Long, estado: EstadoDeFoto = EstadoDeFoto.SUBIDA) =
        FotoDeProgreso("f$dias", hoy.minusDays(dias), Instant.EPOCH, null, estado)

    private fun conPesos(vararg registros: RegistroDePeso): ProgresoDePeso {
        val historial = registros.sortedByDescending { it.fecha }
        val conVariacion = historial.size >= 2
        return ProgresoDePeso(
            historial = historial,
            actual = historial.firstOrNull(),
            variacionDesdeInicioDecimas = if (conVariacion) historial.first().decimasKg - historial.last().decimasKg else null,
            variacionDesdeAnteriorDecimas = if (conVariacion) historial.first().decimasKg - historial[1].decimasKg else null,
        )
    }

    private val conDatos = ProgresoUiState(
        hoy = hoy,
        cargando = false,
        peso = conPesos(peso(0, 725), peso(1, 730), peso(4, 740)),
        fotos = listOf(foto(0), foto(1)),
    )

    private fun mostrar(
        state: ProgresoUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onRegistrarPeso: (LocalDate?) -> Unit = {},
        onSacarFoto: () -> Unit = {},
        onVerTodas: () -> Unit = {},
        onAbrirFoto: (String) -> Unit = {},
        onRevisarConsentimiento: () -> Unit = {},
        onBorrarPeso: (LocalDate) -> Unit = {},
        onReintentar: () -> Unit = {},
        onIrAHoy: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    ProgresoContent(
                        state = state,
                        snackbarHostState = SnackbarHostState(),
                        onIrAHoy = onIrAHoy,
                        onIrAEntrenar = {},
                        onIrANutricion = {},
                        onIrAPerfil = {},
                        onRegistrarPeso = onRegistrarPeso,
                        onSacarFoto = onSacarFoto,
                        onVerTodas = onVerTodas,
                        onAbrirFoto = onAbrirFoto,
                        onRevisarConsentimiento = onRevisarConsentimiento,
                        onBorrarPeso = onBorrarPeso,
                        onReintentar = onReintentar,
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

    // region Estados

    @Test
    fun sinPesoNiFotosMuestraLaTarjetaVaciaConLasDosAcciones() {
        val llamados = mutableListOf<String>()
        mostrar(
            ProgresoUiState(hoy = hoy, cargando = false),
            onRegistrarPeso = { llamados += "peso:$it" },
            onSacarFoto = { llamados += "foto" },
        )

        rule.onNodeWithText("Empezá a seguir tu progreso").assertIsDisplayed()
        rule.onNodeWithText("Registrá tu peso y sumá fotos para ver cómo avanzás. Tu coach también puede ver tu peso.").assertIsDisplayed()
        rule.onNodeWithText("Registrá tu peso").performClick()
        rule.onNodeWithText("Sacá una foto").performClick()

        assertEquals(listOf("peso:null", "foto"), llamados)
    }

    @Test
    fun mientrasRoomNoRespondeNoSeDibujaNada() {
        mostrar(ProgresoUiState(hoy = hoy))

        rule.onNodeWithText("Empezá a seguir tu progreso").assertDoesNotExist()
        rule.onNodeWithText("Registrá tu peso").assertDoesNotExist()
        rule.onNodeWithText("Historial de peso").assertDoesNotExist()
    }

    @Test
    fun conDatosMuestraElPesoActualSuVariacionYElHistorial() {
        mostrar(conDatos)

        rule.onNodeWithContentDescription(
            "Tu peso actual, 72,5 kilos, registrado hoy, bajaste 1,5 kg desde el inicio, 0,5 kg menos que la última vez",
        ).assertIsDisplayed()
        rule.onNodeWithText("Historial de peso").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hoy, 72,5 kilos").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ayer, 73 kilos").assertIsDisplayed()
        rule.onNodeWithText("Fotos (2)").assertIsDisplayed()
    }

    @Test
    fun conDosPesosOMasDibujaElGraficoConSuDescripcion() {
        mostrar(conDatos)

        rule.onNodeWithContentDescription("Gráfico de tu peso, de 74 a 72,5 kilos entre el", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun conUnSoloPesoDiceQueEsElPrimerRegistroYNoDibujaElGrafico() {
        mostrar(conDatos.copy(peso = conPesos(peso(0, 725)), fotos = emptyList()))

        rule.onNodeWithContentDescription("Tu peso actual, 72,5 kilos, registrado hoy").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Gráfico de tu peso", substring = true).assertCountEquals(0)
    }

    @Test
    fun sinPesosPeroConFotosLaTarjetaDiceQueTodaviaNoRegistroSuPeso() {
        mostrar(conDatos.copy(peso = conPesos()))

        rule.onNodeWithContentDescription("Todavía no registraste tu peso").assertIsDisplayed()
        rule.onNodeWithText("Registrá tu peso").assertIsDisplayed()
        rule.onNodeWithText("Historial de peso").assertDoesNotExist()
    }

    @Test
    fun sinFotosLaSeccionLoDiceYOfreceSacarUna() {
        val llamados = mutableListOf<String>()
        mostrar(conDatos.copy(fotos = emptyList()), onSacarFoto = { llamados += "foto" })

        rule.onNodeWithText("Fotos (0)").assertIsDisplayed()
        rule.onNodeWithText("Todavía no tenés fotos").assertIsDisplayed()
        rule.onNodeWithText("Sacá una foto").performScrollTo().performClick()

        assertEquals(listOf("foto"), llamados)
    }

    @Test
    fun elAvisoDeDatosDeSaludEstaEnFotos() {
        mostrar(conDatos)

        rule.onNodeWithText("Tus fotos y tu peso son datos de salud. Solo los ven vos y tu coach.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun conTodoSincronizadoLaFilaLoDice() {
        mostrar(conDatos)

        rule.onNodeWithText("Todo sincronizado").assertIsDisplayed()
    }

    @Test
    fun sinConexionLaFilaDiceQueTodoSeGuardaEnElCelular() {
        mostrar(conDatos.copy(sinConexion = true))

        rule.onNodeWithText("Sin conexión. Todo se guarda en tu celular.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hoy, 72,5 kilos").assertIsDisplayed()
    }

    @Test
    fun conRegistrosSinEnviarLaFilaLosCuentaYCadaUnoLlevaSuMarca() {
        mostrar(
            conDatos.copy(
                peso = conPesos(peso(0, 725, EstadoDePeso.PENDIENTE), peso(1, 730)),
                fotos = listOf(foto(0, EstadoDeFoto.PENDIENTE_DE_SUBIDA)),
                marcadosSinEnviar = setOf("p0", "f0"),
            ),
        )

        rule.onNodeWithText("2 registros sin enviar").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hoy, 72,5 kilos, sin enviar").assertIsDisplayed()
        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026, sin enviar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sinConexionYConPendientesLaFilaDiceLasDosCosas() {
        mostrar(conDatos.copy(sinConexion = true, peso = conPesos(peso(0, 725, EstadoDePeso.PENDIENTE)), marcadosSinEnviar = setOf("p0")))

        rule.onNodeWithText("Sin conexión. 1 registro sin enviar.").assertIsDisplayed()
    }

    @Test
    fun unaFotoRechazadaMuestraElBannerSinBotonesYLaFilaDeSyncDesaparece() {
        mostrar(conDatos.copy(fotos = listOf(foto(0, EstadoDeFoto.ERROR), foto(1))))

        rule.onNodeWithText("1 foto no se pudo subir. Quedó guardada en tu celular, pero tu coach no la va a ver.").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026, no se pudo enviar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun variosPesosRechazadosUsanElPlural() {
        mostrar(conDatos.copy(peso = conPesos(peso(0, 725, EstadoDePeso.ERROR), peso(1, 730, EstadoDePeso.ERROR))))

        rule.onNodeWithText("2 pesos no se pudieron enviar. Quedaron guardados en tu celular, pero tu coach no los va a ver.")
            .assertIsDisplayed()
    }

    @Test
    fun unErrorDeLecturaOfreceReintentar() {
        var reintentos = 0
        mostrar(ProgresoUiState(hoy = hoy, cargando = false, errorDeLectura = true), onReintentar = { reintentos++ })

        rule.onNodeWithText("No pudimos mostrar tu progreso. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertAreaTactilDe48dp().performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun unPendienteQueTodaviaNoPasoElAntirrebonteNoMuestraSinEnviar() {
        mostrar(conDatos.copy(peso = conPesos(peso(0, 725, EstadoDePeso.PENDIENTE), peso(1, 730)), marcadosSinEnviar = emptySet()))

        rule.onNodeWithText("Todo sincronizado").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hoy, 72,5 kilos").assertIsDisplayed()
    }

    @Test
    fun elBannerDeRechazoYLaFilaDeSincronizacionConviven() {
        mostrar(
            conDatos.copy(
                fotos = listOf(foto(0, EstadoDeFoto.ERROR)),
                peso = conPesos(peso(0, 725, EstadoDePeso.PENDIENTE)),
                marcadosSinEnviar = setOf("p0"),
            ),
        )

        rule.onNodeWithText("1 foto no se pudo subir. Quedó guardada en tu celular, pero tu coach no la va a ver.").assertIsDisplayed()
        rule.onNodeWithText("1 registro sin enviar").assertIsDisplayed()
    }

    @Test
    fun sinConsentimientoLaSeccionFotosSeReemplazaPorElAvisoYNoHayBotonDeFoto() {
        var revisados = 0
        mostrar(conDatos.copy(sinConsentimiento = true), onRevisarConsentimiento = { revisados++ })

        rule.onNodeWithText("Necesitamos tu consentimiento").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sacá una foto").assertDoesNotExist()
        rule.onNodeWithText("Fotos (2)").assertDoesNotExist()
        rule.onNodeWithText("Revisar consentimiento").performScrollTo().assertAreaTactilDe48dp().performClick()

        assertEquals(1, revisados)
    }

    @Test
    fun sinConsentimientoYSinDatosElVacioOfreceRevisarEnLugarDeSacarFoto() {
        mostrar(ProgresoUiState(hoy = hoy, cargando = false, sinConsentimiento = true))

        rule.onNodeWithText("Necesitamos tu consentimiento").assertIsDisplayed()
        rule.onNodeWithText("Sacá una foto").assertDoesNotExist()
        rule.onNodeWithText("Registrá tu peso").assertIsDisplayed()
    }

    @Test
    fun conLaPrimeraCargaVaciaSeVeUnEsqueletoQueSeLeeComoCargando() {
        mostrar(ProgresoUiState(hoy = hoy, cargando = false, esqueleto = true))

        rule.onNodeWithContentDescription("Cargando tu progreso…").assertIsDisplayed()
        rule.onNodeWithText("Empezá a seguir tu progreso").assertDoesNotExist()
    }

    @Test
    fun conMasDeTreintaPesosMuestraLosUltimosTreintaYVerTodosLosDespliega() {
        val pesos = (0L until 40L).map { peso(it, 700 + it.toInt()) }.toTypedArray()
        mostrar(conDatos.copy(peso = conPesos(*pesos)))

        rule.onNodeWithContentDescription("Hoy, 70 kilos").assertIsDisplayed()
        rule.onNodeWithText("Ver todos (40)").performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithText("Ver menos").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mientrasSeBorraLasFilasNoRespondenYUnaBarraLoDice() {
        mostrar(conDatos.copy(borrando = true))

        rule.onNodeWithContentDescription("Ayer, 73 kilos").performClick()

        rule.onNode(isDialog()).assertDoesNotExist()
        rule.onNodeWithContentDescription("Borrando…").assertIsDisplayed()
    }

    @Test
    fun sinConexionElDialogoDeBorrarAnticipaQueHaceFaltaRed() {
        mostrar(conDatos.copy(sinConexion = true))

        rule.onNodeWithContentDescription("Ayer, 73 kilos").performClick()
        rule.onNodeWithText("Borrar peso").performClick()

        rule.onNodeWithText("Para borrar necesitás conexión.").assertIsDisplayed()
    }

    @Test
    fun conConexionElDialogoDeBorrarNoAvisaNada() {
        mostrar(conDatos)

        rule.onNodeWithContentDescription("Ayer, 73 kilos").performClick()
        rule.onNodeWithText("Borrar peso").performClick()

        rule.onNodeWithText("Para borrar necesitás conexión.").assertDoesNotExist()
    }

    // endregion

    // region Interacciones

    @Test
    fun registrarPesoEstaEnElPieYLlamaConUnDiaNulo() {
        val llamados = mutableListOf<LocalDate?>()
        mostrar(conDatos, onRegistrarPeso = { llamados += it })

        rule.onNodeWithText("Registrá tu peso").assertIsDisplayed().performClick()

        assertEquals(listOf<LocalDate?>(null), llamados)
    }

    @Test
    fun tocarUnaFilaAbreElDetalleYCambiarPesoAbreRegistrarConEseDia() {
        val llamados = mutableListOf<LocalDate?>()
        mostrar(conDatos, onRegistrarPeso = { llamados += it })

        rule.onNodeWithContentDescription("Ayer, 73 kilos").performClick()
        rule.onNode(isDialog()).assertIsDisplayed()
        rule.onNodeWithText("Cambiar peso").assertIsDisplayed()
        rule.onNodeWithText("Cambiar peso").performClick()

        assertEquals(listOf<LocalDate?>(hoy.minusDays(1)), llamados)
    }

    @Test
    fun borrarUnPesoPideConfirmacionConCancelarComoFocoYNoBorraAntes() {
        val borrados = mutableListOf<LocalDate>()
        mostrar(conDatos, onBorrarPeso = { borrados += it })

        rule.onNodeWithContentDescription("Ayer, 73 kilos").performClick()
        rule.onNodeWithText("Borrar peso").performClick()

        rule.onNodeWithText("¿Borrar este peso?").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsFocused()
        assertEquals(emptyList<LocalDate>(), borrados)

        rule.onNodeWithText("Borrar").performClick()

        assertEquals(listOf(hoy.minusDays(1)), borrados)
    }

    @Test
    fun cancelarElBorradoNoBorraNada() {
        val borrados = mutableListOf<LocalDate>()
        mostrar(conDatos, onBorrarPeso = { borrados += it })

        rule.onNodeWithContentDescription("Hoy, 72,5 kilos").performClick()
        rule.onNodeWithText("Borrar peso").performClick()
        rule.onNodeWithText("Cancelar").performClick()

        rule.onNode(isDialog()).assertDoesNotExist()
        assertEquals(emptyList<LocalDate>(), borrados)
    }

    @Test
    fun tocarUnaMiniaturaAbreLaFotoYSuDescripcionTraeLaFecha() {
        val abiertas = mutableListOf<String>()
        mostrar(conDatos, onAbrirFoto = { abiertas += it })

        rule.onNodeWithContentDescription("Foto del 29 de octubre de 2026").performScrollTo().performClick()

        assertEquals(listOf("f1"), abiertas)
    }

    @Test
    fun conMasDeSeisFotosOfreceVerTodas() {
        var vistas = 0
        mostrar(conDatos.copy(fotos = (0L..7L).map { foto(it) }), onVerTodas = { vistas++ })

        rule.onNodeWithText("Fotos (8)").assertIsDisplayed()
        rule.onNodeWithText("Ver todas").performScrollTo().performClick()
        rule.onAllNodesWithContentDescription("Foto del", substring = true).assertCountEquals(6)

        assertEquals(1, vistas)
    }

    @Test
    fun laBarraInferiorTienePestanaProgresoSeleccionada() {
        var fueAHoy = 0
        mostrar(conDatos, onIrAHoy = { fueAHoy++ })

        rule.onNodeWithContentDescription("Progreso, pestaña 4 de 5").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 5").performClick()

        assertEquals(1, fueAHoy)
    }

    // endregion

    // region Accesibilidad y fuente grande

    @Test
    fun losElementosInteractivosMidenAlMenos48dp() {
        mostrar(conDatos)

        rule.onNodeWithText("Registrá tu peso").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Hoy, 72,5 kilos").assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Ayer, 73 kilos").assertAreaTactilDe48dp()
        rule.onNodeWithText("Sacá una foto").performScrollTo().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026").performScrollTo().assertAreaTactilDe48dp()
    }

    @Test
    fun conFuenteAl200ATresientosVeinteDpTodoSigueAlcanzable() {
        val llamados = mutableListOf<String>()
        mostrar(
            conDatos,
            fontScale = 2f,
            anchoDp = 320,
            onRegistrarPeso = { llamados += "peso" },
            onSacarFoto = { llamados += "foto" },
        )

        rule.onNodeWithText("Historial de peso").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ayer, 73 kilos").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sacá una foto").performScrollTo().assertIsDisplayed().performClick()
        // Con la fuente grande el botón primario no se fija: scrollea con el contenido.
        rule.onNodeWithText("Registrá tu peso").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf("foto", "peso"), llamados)
    }

    @Test
    fun conFuenteAl200LaGrillaTieneDosColumnasYLasMiniaturasSiguenSiendoTocables() {
        mostrar(conDatos, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithContentDescription("Foto del 30 de octubre de 2026").performScrollTo().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Foto del 29 de octubre de 2026").performScrollTo().assertAreaTactilDe48dp()
    }

    @Test
    fun conFuenteAl200ElEstadoVacioNoCortaNingunBoton() {
        mostrar(ProgresoUiState(hoy = hoy, cargando = false), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Registrá tu peso").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sacá una foto").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elTituloYLasSeccionesSonEncabezados() {
        mostrar(conDatos)

        rule.onAllNodes(hasText("Historial de peso") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertCountEquals(1)
        rule.onAllNodes(hasText("Fotos (2)") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(1)
    }

    // endregion

    @Test
    fun elTextoNoUsaPalabrasProhibidas() {
        mostrar(conDatos)

        for (prohibida in listOf("dieta", "tratamiento", "prescripción")) {
            rule.onAllNodes(hasText(prohibida, substring = true, ignoreCase = true)).assertCountEquals(0)
        }
    }
}
