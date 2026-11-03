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
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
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
import androidx.compose.ui.test.getBoundsInRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.testutil.assertAreaTactilDe48dp
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.nutricion.ui.ComidasDeHoy
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Hoy: todos sus estados, "Empezá" y "Continuar", el indicador de sincronización y el cierre de sesión con
 * confirmación.
 */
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
        comidasDeHoy: ComidasDeHoy? = null,
        onIrAEntrenar: () -> Unit = {},
        onIrANutricion: () -> Unit = {},
        onEmpezar: (String) -> Unit = {},
        onContinuar: (String) -> Unit = {},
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
                        comidasDeHoy = comidasDeHoy,
                        onIrAEntrenar = onIrAEntrenar,
                        onIrANutricion = onIrANutricion,
                        onIrAProgreso = {},
                        onEmpezar = onEmpezar,
                        onContinuar = onContinuar,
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

    private val enCurso = EntrenamientoEnCurso(
        id = "e-1",
        versionRutina = 1,
        posicionDelDia = 0,
        nombreDelDia = "Pecho y tríceps",
        seriesHechas = 3,
        seriesTotales = 12,
        horaDeInicio = LocalTime.of(18, 32),
    )

    @Test
    fun conFuenteGrandeEmpezaVaAntesQueLaTarjetaDeRacha() {
        val racha = com.glasser.android.feature.engagement.domain.Racha(
            actual = 5, maxima = 12, ultimaActividad = java.time.LocalDate.of(2026, 11, 2), enRiesgoHoy = false,
            diasActivosEstaSemana = 4, actualizadaEn = java.time.Instant.now(),
        )
        mostrar(
            conRutina.copy(racha = com.glasser.android.feature.engagement.ui.RachaUiState.Contenido(racha)),
            fontScale = 2f,
            anchoDp = 320,
        )

        val empeza = rule.onNodeWithText("Empezá").getUnclippedBoundsInRoot().top
        val tarjeta = rule.onNodeWithText("Tu racha").getUnclippedBoundsInRoot().top
        assertTrue(empeza < tarjeta)
    }

    @Test
    fun conRutinaMuestraSaludoYElDiaQueToca() {
        mostrar(conRutina)

        rule.onNodeWithText("Hola, Tomás.").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertIsDisplayed()
        rule.onNodeWithText("Te toca").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("4 ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra · 4 x 8-12").assertIsDisplayed()
        rule.onNodeWithText("Aperturas con mancuernas · 3 x 12").assertIsDisplayed()
        rule.onNodeWithText("y 1 más").assertIsDisplayed()
        rule.onNodeWithText("Entrenamiento en curso").assertDoesNotExist()
        rule.onNodeWithText("Continuar").assertDoesNotExist()
    }

    @Test
    fun empezaEsUnBotonDe56DpAAnchoCompletoEnLaMitadInferior() {
        mostrar(conRutina)

        val boton = rule.onNodeWithText("Empezá").assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(56.dp)
        val limites = boton.getUnclippedBoundsInRoot()
        val pantalla = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("el botón está en la mitad inferior", limites.top > pantalla.height / 2)
        // A ancho completo: solo deja los márgenes de pantalla.
        assertTrue("el botón ocupa el ancho", limites.width >= pantalla.width - 48.dp)
    }

    @Test
    fun empezaLlamaConElDiaQueTocaYSuNombreAccesibleDiceDeQueDiaEs() {
        val llamados = mutableListOf<String>()
        mostrar(conRutina, onEmpezar = { llamados += it })

        rule.onNodeWithContentDescription("Empezá el Día 1, Pecho y tríceps").performClick()

        assertEquals(listOf("dia-1"), llamados)
    }

    @Test
    fun conElDiaSugeridoEnLaSegundaPosicionEmpezaUsaEseDia() {
        val llamados = mutableListOf<String>()
        mostrar(
            InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo(), posicionDiaSugerido = 1),
            ),
            onEmpezar = { llamados += it },
        )

        rule.onNodeWithText("Día 2").assertIsDisplayed()
        rule.onNodeWithContentDescription("Empezá el Día 2").performClick()

        assertEquals(listOf("dia-2"), llamados)
    }

    @Test
    fun mientrasSeCreaLaSesionEmpezaNoSePuedeVolverATocar() {
        mostrar(conRutina.copy(empezando = true))

        rule.onNodeWithText("Empezá").assertIsNotEnabled()
    }

    @Test
    fun conUnaSesionEnCursoLaTarjetaDiceCuantoHizoYCuandoEmpezoYElBotonEsContinuar() {
        val continuados = mutableListOf<String>()
        mostrar(conRutina.copy(entrenamiento = enCurso), onContinuar = { continuados += it })

        rule.onNodeWithText("Entrenamiento en curso").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("Hiciste 3 de 12 series").assertIsDisplayed()
        rule.onNodeWithText("Empezaste a las 18:32").assertIsDisplayed()
        rule.onNodeWithText("Te toca").assertDoesNotExist()
        rule.onNodeWithText("Empezá").assertDoesNotExist()
        rule.onNodeWithText("Continuar").assertIsDisplayed().assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(listOf("e-1"), continuados)
    }

    @Test
    fun laTarjetaYElBotonEnCursoSeLeenParaTalkBack() {
        mostrar(conRutina.copy(entrenamiento = enCurso))

        rule.onNodeWithContentDescription(
            "Día 1, Pecho y tríceps. Hiciste 3 de 12 series. Empezaste a las 18:32.",
        ).assertIsDisplayed()
        // "En curso" lo aporta el estado de la tarjeta: la descripción no lo repite.
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "En curso")).assertExists()
        rule.onNodeWithContentDescription("Continuar el Día 1, Pecho y tríceps").assertIsDisplayed()
    }

    @Test
    fun sinSeriesTodaviaLoDiceConSusPalabras() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(seriesHechas = 0)))

        rule.onNodeWithText("Todavía no registraste ninguna serie").assertIsDisplayed()
    }

    @Test
    fun conUnaSolaSerieYUnaSolaPlanificadaUsaElSingular() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(seriesHechas = 1, seriesTotales = 1)))

        rule.onNodeWithText("Hiciste 1 de 1 serie").assertIsDisplayed()
    }

    @Test
    fun conMasSeriesQueLasPlanificadasPorExtrasNoDiceHiciste14De12() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(seriesHechas = 14, seriesTotales = 12)))

        rule.onNodeWithText("Hiciste 14 series").assertIsDisplayed()
        rule.onNodeWithText("Hiciste 14 de 12 series").assertDoesNotExist()
    }

    @Test
    fun conUnaUnicaSerieDeMasUsaElSingularSinElTotal() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(seriesHechas = 1, seriesTotales = 0)))

        rule.onNodeWithText("Hiciste 1 serie").assertIsDisplayed()
    }

    @Test
    fun conLasSeriesJustoIgualesALasPlanificadasSigueDiciendoDeTotal() {
        mostrar(conRutina.copy(entrenamiento = enCurso.copy(seriesHechas = 12, seriesTotales = 12)))

        rule.onNodeWithText("Hiciste 12 de 12 series").assertIsDisplayed()
    }

    @Test
    fun conUnaSesionDeOtraVersionDeLaRutinaHoyIgualMuestraLaSesionEnCurso() {
        mostrar(
            InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo().copy(version = 2)),
                entrenamiento = enCurso.copy(versionRutina = 1, nombreDelDia = "Espalda vieja"),
            ),
        )

        rule.onNodeWithText("Día 1 · Espalda vieja").assertIsDisplayed()
        rule.onNodeWithText("Continuar").assertIsDisplayed()
    }

    @Test
    fun laSesionEnCursoSeMuestraAunqueLaRutinaNoEsteEnElCelular() {
        mostrar(
            InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.NuncaDescargadaSinConexion,
                entrenamiento = enCurso,
            ),
        )

        rule.onNodeWithText("Entrenamiento en curso").assertIsDisplayed()
        rule.onNodeWithText("Continuar").assertIsDisplayed()
        rule.onNodeWithText("Todavía no bajamos tu rutina").assertDoesNotExist()
    }

    @Test
    fun hastaQueRoomRespondeNoHayBotonDeEmpezar() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.Inicializando, entrenamiento = enCurso))

        rule.onNodeWithText("Continuar").assertDoesNotExist()
        rule.onNodeWithText("Empezá").assertDoesNotExist()
    }

    @Test
    fun sinRutinaNoHayBotonDeEmpezar() {
        mostrar(InicioAlumnoUiState(rutina = EstadoRutinaAlumno.SinRutina))

        rule.onNodeWithText("Empezá").assertDoesNotExist()
    }

    @Test
    fun conFuenteAl200ElBotonDeEmpezarPasaDentroDelScrollYSigueAlcanzable() {
        val llamados = mutableListOf<String>()
        mostrar(conRutina, fontScale = 2f, anchoDp = 320, onEmpezar = { llamados += it })

        rule.onNodeWithText("Empezá").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(listOf("dia-1"), llamados)
    }

    @Test
    fun conFuenteAl200ContinuarTambienQuedaAlcanzable() {
        mostrar(conRutina.copy(entrenamiento = enCurso), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Continuar").performScrollTo().assertIsDisplayed()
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

        rule.onNodeWithContentDescription("Hoy, pestaña 1 de 4").assertIsSelected()
        rule.onNodeWithContentDescription("Entrenar, pestaña 2 de 4").performClick()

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

    private fun envio(series: Int = 0, otras: Boolean = false, rechazadas: Int = 0) =
        EstadoDeEnvio(seriesSinEnviar = series, hayOtrasOperacionesSinEnviar = otras, seriesRechazadas = rechazadas)

    /** Hoy con lo que dice la cola, ya pasado el retraso de la fila de pendiente. */
    private fun conEnvio(envio: EstadoDeEnvio, sinConexion: Boolean = false) =
        conRutina.copy(envio = envio, pendienteVisible = true, sinConexion = sinConexion)

    @Test
    fun laBarraInferiorTieneCuatroPestanasYLlevaANutricion() {
        var fueANutricion = 0
        mostrar(conRutina, onIrANutricion = { fueANutricion++ })

        rule.onNodeWithContentDescription("Nutrición, pestaña 3 de 4").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNodeWithContentDescription("Nutrición, pestaña 3 de 4").performClick()

        assertEquals(1, fueANutricion)
    }

    @Test
    fun lasComidasPendientesSonLaTarjetaDeAccesoDirectoAUnSoloDestinoTactil() {
        var aberturas = 0
        mostrar(
            conRutina,
            comidasDeHoy = ComidasDeHoy(kcalDeDiferencia = 860, kcalAsignadas = 2_100, proxima = "Almuerzo"),
            onIrANutricion = { aberturas++ },
        )

        rule.onNodeWithText("Tus comidas de hoy").assertIsDisplayed()
        rule.onNodeWithText("Te faltan 860 kcal").assertIsDisplayed()
        rule.onNodeWithText("Próxima: Almuerzo").assertIsDisplayed()
        // Es un atajo de lectura: no trae "Comí lo asignado" ni ningún otro botón propio.
        rule.onNodeWithText("Comí lo asignado").assertDoesNotExist()
        val tarjeta = rule.onNodeWithContentDescription("Tus comidas de hoy. Te faltan 860 kcal. Próxima: Almuerzo. Abre Nutrición.")
        tarjeta.assertAreaTactilDe48dp().performClick()

        assertEquals(1, aberturas)
    }

    @Test
    fun laTarjetaDeComidasSeLeeComoUnSoloElementoParaTalkBack() {
        mostrar(
            conRutina,
            comidasDeHoy = ComidasDeHoy(kcalDeDiferencia = 860, kcalAsignadas = 2_100, proxima = "Almuerzo"),
        )

        rule.onNodeWithContentDescription("Tus comidas de hoy. Te faltan 860 kcal. Próxima: Almuerzo. Abre Nutrición.")
            .assertIsDisplayed()
    }

    @Test
    fun conTodasLasComidasRegistradasLaTarjetaLoDice() {
        mostrar(conRutina, comidasDeHoy = ComidasDeHoy(kcalDeDiferencia = 0, kcalAsignadas = 2_100, proxima = null))

        rule.onNodeWithText("Registraste todas las comidas de hoy.").assertIsDisplayed()
    }

    @Test
    fun conSoloComidasLibresLaTarjetaNoDiceCuantoFalta() {
        mostrar(conRutina, comidasDeHoy = ComidasDeHoy(kcalDeDiferencia = null, kcalAsignadas = 2_100, proxima = "Cena"))

        rule.onNodeWithText("Próxima: Cena").assertIsDisplayed()
        rule.onNodeWithText("kcal", substring = true).assertDoesNotExist()
    }

    @Test
    fun sinPlanEseDiaLaTarjetaNoSeMuestra() {
        mostrar(conRutina, comidasDeHoy = null)

        rule.onNodeWithText("Tus comidas de hoy").assertDoesNotExist()
    }

    @Test
    fun laTarjetaDeComidasTambienSeMuestraSinRutina() {
        mostrar(
            InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.SinRutina),
            comidasDeHoy = ComidasDeHoy(kcalDeDiferencia = 100, kcalAsignadas = 2_100, proxima = "Merienda"),
        )

        rule.onNodeWithText("Tus comidas de hoy").assertIsDisplayed()
        rule.onNodeWithText("Tu coach todavía no te asignó una rutina").assertIsDisplayed()
    }

    @Test
    fun unaComidaSinEnviarSeCuentaComoRegistroEnLaFilaDeSincronizacion() {
        mostrar(conEnvio(EstadoDeEnvio(0, hayOtrasOperacionesSinEnviar = true, seriesRechazadas = 0, comidasSinEnviar = 1)))

        rule.onNodeWithText("1 registro sin enviar").assertIsDisplayed()
    }

    @Test
    fun unaComidaRechazadaSeCuentaComoRegistroEnElBanner() {
        mostrar(conEnvio(EstadoDeEnvio(0, false, seriesRechazadas = 1, comidasRechazadas = 1)))

        rule.onNodeWithText("2 registros no se pudieron enviar", substring = true).assertIsDisplayed()
    }

    @Test
    fun conUnaSerieSinEnviarDiceCuantosRegistrosFaltan() {
        mostrar(conEnvio(envio(series = 1)))

        rule.onNodeWithText("1 registro sin enviar").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
    }

    @Test
    fun conVariasSeriesSinEnviarUsaElPlural() {
        mostrar(conEnvio(envio(series = 3)))

        rule.onNodeWithText("3 registros sin enviar").assertIsDisplayed()
    }

    @Test
    fun sinConexionYConSeriesSinEnviarDiceLasDosCosas() {
        mostrar(conEnvio(envio(series = 3), sinConexion = true))

        rule.onNodeWithText("Sin conexión. 3 registros sin enviar.").assertIsDisplayed()
    }

    @Test
    fun sinConexionYConUnaSerieSinEnviarUsaElSingular() {
        mostrar(conEnvio(envio(series = 1), sinConexion = true))

        rule.onNodeWithText("Sin conexión. 1 registro sin enviar.").assertIsDisplayed()
    }

    @Test
    fun conSoloOperacionesDeLaSesionSinEnviarNoCuentaRegistros() {
        mostrar(conEnvio(envio(otras = true)))

        rule.onNodeWithText("Hay datos sin enviar.").assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
    }

    @Test
    fun sinConexionYConSoloOperacionesDeLaSesionSinEnviarLoDiceAsi() {
        mostrar(conEnvio(envio(otras = true), sinConexion = true))

        rule.onNodeWithText("Sin conexión. Hay datos sin enviar.").assertIsDisplayed()
    }

    @Test
    fun conLasSeriesYLasOperacionesSinEnviarCuentaSoloLasSeries() {
        mostrar(conEnvio(envio(series = 2, otras = true)))

        rule.onNodeWithText("2 registros sin enviar").assertIsDisplayed()
        rule.onNodeWithText("Hay datos sin enviar.").assertDoesNotExist()
    }

    @Test
    fun mientrasNoPasaElRetrasoLaFilaNoMuestraLoPendiente() {
        mostrar(conRutina.copy(envio = envio(series = 2), pendienteVisible = false))

        rule.onNodeWithText("Todo sincronizado").assertIsDisplayed()
        rule.onNodeWithText("2 registros sin enviar").assertDoesNotExist()
    }

    @Test
    fun conRechazadasElBannerCuentaPorSerie() {
        mostrar(conEnvio(envio(rechazadas = 2)))

        rule.onNodeWithText(
            "2 registros no se pudieron enviar. Quedaron guardados en tu celular, pero tu coach no los va a ver.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Todo sincronizado").assertDoesNotExist()
    }

    @Test
    fun conUnaRechazadaElBannerUsaElSingular() {
        mostrar(conEnvio(envio(rechazadas = 1)))

        rule.onNodeWithText(
            "1 registro no se pudo enviar. Quedó guardado en tu celular, pero tu coach no lo va a ver.",
        ).assertIsDisplayed()
    }

    @Test
    fun elBannerDeRechazadasNoTieneAccionesNiBotones() {
        mostrar(conEnvio(envio(rechazadas = 2)))

        listOf("Ver detalle", "Entendido", "Reintentar", "Descartar", "Cerrar").forEach {
            rule.onNodeWithText(it).assertDoesNotExist()
        }
        // Los únicos controles son "Cerrar sesión" (barra), "Empezá" y la barra inferior: nada dentro del banner.
        val banner = rule.onNode(hasText("2 registros", substring = true)).fetchSemanticsNode()
        assertFalse(banner.config.contains(SemanticsActions.OnClick))
    }

    @Test
    fun conRechazadasYPendientesLaFilaDePendienteVaDebajoDelBanner() {
        mostrar(conEnvio(envio(series = 1, rechazadas = 1)))

        val banner = rule.onNodeWithText("1 registro no se pudo enviar", substring = true).getBoundsInRoot()
        val fila = rule.onNodeWithText("1 registro sin enviar").getBoundsInRoot()
        assertTrue("la fila de pendiente va debajo del banner", fila.top >= banner.bottom)
    }

    @Test
    fun elBannerDeRechazadasSeLeeComoUnaRegionActiva() {
        mostrar(conEnvio(envio(rechazadas = 1)))

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasText("1 registro no se pudo enviar", substring = true),
        ).assertIsDisplayed()
    }

    @Test
    fun conFuenteAl200ElBannerSigueVisibleYSinBotones() {
        mostrar(conEnvio(envio(series = 2, rechazadas = 3)), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("3 registros no se pudieron enviar", substring = true).assertIsDisplayed()
        rule.onNodeWithText("2 registros sin enviar").assertIsDisplayed()
        rule.onAllNodes(hasClickAction() and hasText("registros", substring = true)).assertCountEquals(0)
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

    private val parrafoSiempre = "Vas a tener que volver a ingresar con tu email y tu contraseña."
    private val parrafoSinConexion =
        "Estás sin conexión. Para volver a entrar vas a necesitar conexión y, hasta entonces, no vas a poder entrenar."
    private val parrafoEnCurso = "Tenés un entrenamiento sin terminar. Lo vas a poder continuar cuando vuelvas a entrar."
    private val parrafoVarios =
        "Tenés 3 registros sin enviar. No se pierden: quedan guardados en este celular y se envían " +
            "cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían."
    private val parrafoUno =
        "Tenés 1 registro sin enviar. No se pierde: queda guardado en este celular y se envía " +
            "cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no lo ve ni se le envía."
    private val parrafoOtras =
        "Tenés datos de tu entrenamiento sin enviar. No se pierden: quedan guardados en este celular y se envían " +
            "cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían."

    @Test
    fun elDialogoConVariasSeriesPendientesDiceCuantasSonYQueSeEnvianAlVolverAEntrarConLaMismaCuenta() {
        mostrar(conRutina.copy(confirmandoCierre = true, envio = envio(series = 3)))

        rule.onNodeWithText(parrafoVarios).assertIsDisplayed()
        rule.onNodeWithText("Descartar").assertDoesNotExist()
    }

    @Test
    fun elDialogoConUnaSeriePendienteUsaElSingular() {
        mostrar(conRutina.copy(confirmandoCierre = true, envio = envio(series = 1)))

        rule.onNodeWithText(parrafoUno).assertIsDisplayed()
    }

    @Test
    fun elDialogoConSoloOperacionesDeLaSesionNoDiceUnNumero() {
        mostrar(conRutina.copy(confirmandoCierre = true, envio = envio(otras = true)))

        rule.onNodeWithText(parrafoOtras).assertIsDisplayed()
    }

    @Test
    fun elDialogoCuentaLasSeriesAunqueLaFilaDeHoyTodaviaNoLasMuestre() {
        mostrar(conRutina.copy(confirmandoCierre = true, envio = envio(series = 3), pendienteVisible = false))

        rule.onNodeWithText(parrafoVarios).assertIsDisplayed()
    }

    @Test
    fun elDialogoSinPendientesNiEntrenamientoEnCursoNoTieneEsosParrafos() {
        mostrar(conRutina.copy(confirmandoCierre = true, envio = envio(rechazadas = 2)))

        rule.onNodeWithText(parrafoSiempre).assertIsDisplayed()
        rule.onNodeWithText(parrafoEnCurso).assertDoesNotExist()
        rule.onNodeWithText("registros sin enviar", substring = true).assertDoesNotExist()
        rule.onNodeWithText("datos de tu entrenamiento", substring = true).assertDoesNotExist()
    }

    @Test
    fun elDialogoConUnEntrenamientoEnCursoAvisaQueSePuedeContinuarAlVolverAEntrar() {
        mostrar(conRutina.copy(confirmandoCierre = true, entrenamiento = enCurso))

        rule.onNodeWithText(parrafoEnCurso).assertIsDisplayed()
    }

    @Test
    fun losParrafosDelDialogoVanEnElOrdenDeLaSpec() {
        mostrar(
            conRutina.copy(
                confirmandoCierre = true,
                cierreSinConexion = true,
                entrenamiento = enCurso,
                envio = envio(series = 3),
            ),
        )

        val parrafos = listOf(parrafoSiempre, parrafoSinConexion, parrafoEnCurso, parrafoVarios)
        val arriba = parrafos.map { rule.onNodeWithText(it).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(arriba.sorted(), arriba)
        assertEquals(parrafos.size, arriba.distinct().size)
    }

    @Test
    fun conFuenteAl200ElDialogoConTodosLosParrafosSeAlcanzaYSusBotonesTienenAreaTactil() {
        mostrar(
            conRutina.copy(
                confirmandoCierre = true,
                cierreSinConexion = true,
                entrenamiento = enCurso,
                envio = envio(series = 3),
            ),
            fontScale = 2f,
            anchoDp = 320,
        )

        rule.onNodeWithText(parrafoVarios).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancelar").assertIsDisplayed().assertAreaTactilDe48dp()
        rule.onNode(hasText("Cerrar sesión") and hasAnyAncestor(isDialog())).assertIsDisplayed().assertAreaTactilDe48dp()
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
