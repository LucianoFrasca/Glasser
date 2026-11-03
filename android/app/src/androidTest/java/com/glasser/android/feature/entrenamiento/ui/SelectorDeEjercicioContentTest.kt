package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import com.glasser.android.testutil.assertAreaTactilDe48dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Selector de ejercicios del alumno: lista, filtros, "ya está", y los estados sin catálogo (spec §13.2). */
@RunWith(AndroidJUnit4::class)
class SelectorDeEjercicioContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val pecho = GrupoMuscular("g1", "Pecho")
    private val espalda = GrupoMuscular("g2", "Espalda")
    private val aperturas = Ejercicio("e1", "Aperturas con mancuernas", pecho)
    private val press = Ejercicio("e2", "Press de banca plano con barra", pecho)

    private val alCambiar = SelectorDeEjercicioUiState(
        modo = ModoDelSelector.Cambiar("er-1"),
        ejercicioACambiar = "Press de banca plano con barra",
        grupoSeleccionadoId = pecho.id,
        grupos = listOf(pecho, espalda),
        ejercicios = listOf(aperturas, press),
        hayCopiaLocal = true,
        idsEnLaSesion = setOf(press.id),
    )

    private val alAgregar = alCambiar.copy(
        modo = ModoDelSelector.Agregar,
        ejercicioACambiar = null,
        grupoSeleccionadoId = null,
    )

    private val sinCatalogo = SelectorDeEjercicioUiState(
        modo = ModoDelSelector.Agregar,
        ejercicios = emptyList(),
        hayCopiaLocal = false,
        sincronizoAlgunaVez = true,
        errorSincro = ErrorDeCatalogo.SinConexion(),
    )

    /** El chip de un grupo: los ejercicios de la lista también dicen "Pecho", pero no se seleccionan. */
    private fun chip(nombre: String) = rule.onNode(hasText(nombre) and isSelectable())

    private class Llamados {
        var volver = 0
        val texto = mutableListOf<String>()
        val grupo = mutableListOf<String?>()
        var limpiar = 0
        var reintentar = 0
        val elegidos = mutableListOf<Ejercicio>()
    }

    private val llamados = Llamados()

    private fun mostrar(state: SelectorDeEjercicioUiState, fontScale: Float = 1f, anchoDp: Int? = null) {
        rule.setContent {
            GlasserTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                        SelectorDeEjercicioContent(
                            state = state,
                            snackbarHostState = SnackbarHostState(),
                            onVolver = { llamados.volver++ },
                            onTextoChange = { llamados.texto += it },
                            onGrupoChange = { llamados.grupo += it },
                            onLimpiarFiltros = { llamados.limpiar++ },
                            onReintentar = { llamados.reintentar++ },
                            onEjercicioClick = { llamados.elegidos += it },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun alCambiarMuestraQueSeCambiaYQueLaRutinaNoCambia() {
        mostrar(alCambiar)

        rule.onNodeWithText("Cambiar ejercicio").assertIsDisplayed()
        rule.onNodeWithText("Vas a cambiar: Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("Tu rutina no cambia. Esto vale solo para este entrenamiento.").assertIsDisplayed()
    }

    @Test
    fun alAgregarElTituloEsOtroNoDiceQueSeCambiaPeroLaRutinaNoCambiaSigueALaVista() {
        mostrar(alAgregar)

        rule.onNodeWithText("Agregar un ejercicio").assertIsDisplayed()
        rule.onNodeWithText("Vas a cambiar", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Tu rutina no cambia. Esto vale solo para este entrenamiento.").assertIsDisplayed()
    }

    @Test
    fun alCambiarElGrupoDelOriginalVieneElegidoYTodosLoAmplia() {
        mostrar(alCambiar)

        chip("Pecho").assertIsSelected()
        chip("Todos").assertIsNotSelected().performClick()

        assertEquals(listOf<String?>(null), llamados.grupo)
    }

    @Test
    fun alAgregarTodosVieneElegidoYLosChipsEligenUnGrupo() {
        mostrar(alAgregar)

        chip("Todos").assertIsSelected()
        chip("Espalda").assertIsNotSelected().assertAreaTactilDe48dp().performClick()

        assertEquals(listOf<String?>("g2"), llamados.grupo)
    }

    @Test
    fun losChipsDeGrupoSeAnuncianComoUnaListaDeSeleccionUnica() {
        mostrar(alCambiar)

        rule.onNode(
            SemanticsMatcher("grupo de selección única de 3 chips") {
                SemanticsProperties.SelectableGroup in it.config &&
                    it.config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount == 3
            },
        ).assertExists()
        listOf("Todos" to 0, "Pecho" to 1, "Espalda" to 2).forEach { (nombre, posicion) ->
            val info = chip(nombre).fetchSemanticsNode().config
                .getOrNull(SemanticsProperties.CollectionItemInfo)
            assertEquals("posición de $nombre", posicion, info?.rowIndex)
        }
    }

    @Test
    fun tocarUnEjercicioLoEligeConUnSoloToque() {
        mostrar(alCambiar)

        rule.onNodeWithContentDescription("Aperturas con mancuernas, Pecho").performClick()

        assertEquals(listOf(aperturas), llamados.elegidos)
    }

    @Test
    fun unEjercicioQueYaEstaEnElEntrenamientoLoDiceConTextoYNoSePuedeElegir() {
        mostrar(alCambiar)

        rule.onNodeWithText("Ya está en tu entrenamiento").assertIsDisplayed()
        rule.onNodeWithContentDescription("Press de banca plano con barra, Pecho, ya está en tu entrenamiento")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .performClick()

        assertTrue(llamados.elegidos.isEmpty())
        // El otro sigue siendo un botón normal.
        rule.onAllNodesWithText("Ya está en tu entrenamiento").assertCountEquals(1)
    }

    @Test
    fun laListaAnunciaCuantosEjerciciosHaySoloDespuesDeTocarUnFiltro() {
        mostrar(alCambiar)
        val anuncio = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 ejercicios")

        // Al abrir no se anuncia ningún conteo: el grupo del original recién se resuelve contra el catálogo.
        rule.onNode(anuncio).assertDoesNotExist()
        chip("Todos").performClick()

        rule.onNode(anuncio).assertExists()
    }

    @Test
    fun elBuscadorAvisaElTextoYElBotonParaBorrarMide48DpYLimpiaLaBusqueda() {
        mostrar(alAgregar.copy(texto = "remo"))

        rule.onNode(hasSetTextAction()).performTextReplacement("remo con")
        rule.onNodeWithContentDescription("Borrar búsqueda").assertAreaTactilDe48dp().performClick()

        assertEquals(listOf("remo con", ""), llamados.texto)
    }

    @Test
    fun sinTextoNoHayBotonParaBorrar() {
        mostrar(alAgregar)

        rule.onNodeWithContentDescription("Borrar búsqueda").assertDoesNotExist()
    }

    @Test
    fun sinResultadosOfreceLimpiarLosFiltros() {
        mostrar(alAgregar.copy(ejercicios = emptyList(), texto = "zzz"))

        rule.onNodeWithText("No encontramos ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Probá con otra palabra o con otro grupo muscular.").assertIsDisplayed()
        rule.onNodeWithText("Limpiar filtros").assertAreaTactilDe48dp().performClick()

        assertEquals(1, llamados.limpiar)
    }

    @Test
    fun sinCatalogoYSinConexionDiceQueTodaviaNoBajaronConUnReintentarAAnchoCompleto() {
        mostrar(sinCatalogo)

        rule.onNodeWithText("Todavía no bajamos los ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Conectate una vez para verlos. Después los vas a poder usar sin conexión.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertHeightIsAtLeast(56.dp).performClick()
        // No hay nada que filtrar: ni buscador ni chips.
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        rule.onNodeWithText("Todos").assertDoesNotExist()
        // Sigue diciendo que la rutina no cambia.
        rule.onNodeWithText("Tu rutina no cambia. Esto vale solo para este entrenamiento.").assertIsDisplayed()

        assertEquals(1, llamados.reintentar)
    }

    @Test
    fun mientrasReintentaElMensajeSigueYElBotonNoSePuedeVolverATocar() {
        mostrar(sinCatalogo.copy(sincronizando = true))

        rule.onNodeWithText("Todavía no bajamos los ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Reintentar").assertIsNotEnabled()
        rule.onNodeWithText("Buscando ejercicios…").assertDoesNotExist()
    }

    @Test
    fun unErrorAlBajarElCatalogoTieneSuPropioMensajeYReintentar() {
        mostrar(sinCatalogo.copy(errorSincro = ErrorDeCatalogo.Inesperado()))

        rule.onNodeWithText("No pudimos bajar los ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Probá de nuevo en un rato.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, llamados.reintentar)
    }

    @Test
    fun unCatalogoVacioEnElServidorTieneSuMensaje() {
        mostrar(sinCatalogo.copy(errorSincro = null))

        rule.onNodeWithText("El catálogo está vacío").assertIsDisplayed()
        rule.onNodeWithText("Todavía no hay ejercicios para elegir.").assertIsDisplayed()
    }

    @Test
    fun mientrasBajaElCatalogoPorPrimeraVezSeVeBuscandoEjercicios() {
        mostrar(sinCatalogo.copy(sincronizoAlgunaVez = false, sincronizando = true, errorSincro = null))

        rule.onNodeWithText("Buscando ejercicios…").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
    }

    @Test
    fun laFlechaDelTituloVuelveSinCambiarNada() {
        mostrar(alCambiar)

        rule.onNodeWithContentDescription("Volver").assertAreaTactilDe48dp().performClick()

        assertEquals(1, llamados.volver)
    }

    @Test
    fun conFuenteAl200ALaListaYLosFiltrosScrollleanJuntosYNingunTextoSeCorta() {
        mostrar(alCambiar, fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Vas a cambiar: Press de banca plano con barra").assertIsDisplayed()
        rule.onNodeWithText("Tu rutina no cambia. Esto vale solo para este entrenamiento.").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Ya está en tu entrenamiento"))
        rule.onNodeWithText("Ya está en tu entrenamiento").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sinCatalogoConFuenteAl200ElContextoScrolleaConElMensajeYElReintentarSeAlcanza() {
        mostrar(
            sinCatalogo.copy(modo = ModoDelSelector.Cambiar("er-1"), ejercicioACambiar = "Press de banca plano con barra"),
            fontScale = 2f,
            anchoDp = 320,
        )

        rule.onNodeWithText("Todavía no bajamos los ejercicios").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Tu rutina no cambia. Esto vale solo para este entrenamiento.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp)
    }
}
