package com.glasser.android.feature.rutinas.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla C del constructor: lista, filtros y los estados de error, vacío y sin conexión. */
@RunWith(AndroidJUnit4::class)
class SelectorEjerciciosContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val pecho = GrupoMuscular("g1", "Pecho")
    private val espalda = GrupoMuscular("g2", "Espalda")
    private val press = Ejercicio("e1", "Press de banca plano con barra", pecho)
    private val inclinado = Ejercicio("e2", "Press inclinado con mancuernas", pecho)

    private val conLista = SelectorEjerciciosUiState(
        grupos = listOf(pecho, espalda),
        ejercicios = listOf(press, inclinado),
        hayCopiaLocal = true,
        sincronizoAlgunaVez = true,
    )

    private fun mostrar(
        state: SelectorEjerciciosUiState,
        idsEnElDia: Set<String> = emptySet(),
        onTextoChange: (String) -> Unit = {},
        onGrupoChange: (String?) -> Unit = {},
        onLimpiarFiltros: () -> Unit = {},
        onReintentar: () -> Unit = {},
        onEjercicioClick: (Ejercicio) -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                SelectorEjerciciosContent(
                    state = state,
                    tituloDia = "Día 1",
                    idsEnElDia = idsEnElDia,
                    onVolver = {},
                    onTextoChange = onTextoChange,
                    onGrupoChange = onGrupoChange,
                    onLimpiarFiltros = onLimpiarFiltros,
                    onReintentar = onReintentar,
                    onEjercicioClick = onEjercicioClick,
                )
            }
        }
    }

    @Test
    fun muestraTituloDelDiaGruposYEjercicios() {
        mostrar(conLista)

        rule.onNodeWithText("Agregar ejercicio · Día 1").assertIsDisplayed()
        rule.onNodeWithText("Todos").assertIsDisplayed()
        rule.onNodeWithText("Espalda").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
    }

    @Test
    fun tocarUnEjercicioLoElige() {
        val elegidos = mutableListOf<Ejercicio>()
        mostrar(conLista, onEjercicioClick = { elegidos += it })

        rule.onNodeWithText("Press de banca plano con barra").performClick()

        assertEquals(listOf(press), elegidos)
    }

    @Test
    fun unEjercicioQueYaEstaEnElDiaLoDiceYNoSePuedeElegir() {
        val elegidos = mutableListOf<Ejercicio>()
        mostrar(conLista, idsEnElDia = setOf("e2"), onEjercicioClick = { elegidos += it })

        rule.onNodeWithText("Ya está en el día").assertIsDisplayed()
        rule.onNodeWithContentDescription("Press inclinado con mancuernas, Pecho, ya está en el día, no disponible")
            .assertIsNotEnabled()
            .performClick()

        assertEquals(emptyList<Ejercicio>(), elegidos)
    }

    @Test
    fun tocarUnGrupoLoFiltra() {
        val grupos = mutableListOf<String?>()
        mostrar(conLista, onGrupoChange = { grupos += it })

        rule.onNodeWithText("Espalda").performClick()
        rule.onNodeWithText("Todos").performClick()

        assertEquals(listOf("g2", null), grupos)
    }

    @Test
    fun conTextoApareceElBotonParaBorrarLaBusqueda() {
        val textos = mutableListOf<String>()
        mostrar(conLista.copy(texto = "pre"), onTextoChange = { textos += it })

        rule.onNodeWithContentDescription("Borrar búsqueda").performClick()

        assertEquals(listOf(""), textos)
    }

    @Test
    fun sinResultadosOfreceLimpiarLosFiltros() {
        var limpiados = 0
        mostrar(
            conLista.copy(ejercicios = emptyList(), texto = "zzz"),
            onLimpiarFiltros = { limpiados++ },
        )

        rule.onNodeWithText("No encontramos ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Probá con otra palabra o con otro grupo muscular.").assertIsDisplayed()
        rule.onNodeWithText("limpiar filtros").performClick()

        assertEquals(1, limpiados)
    }

    @Test
    fun sinCopiaLocalYSinConexionMuestraErrorConReintento() {
        var reintentos = 0
        mostrar(
            SelectorEjerciciosUiState(
                ejercicios = emptyList(),
                hayCopiaLocal = false,
                sincronizoAlgunaVez = true,
                errorSincro = ErrorDeCatalogo.SinConexion(),
            ),
            onReintentar = { reintentos++ },
        )

        rule.onNodeWithText("Estás sin conexión. Conectate para ver el catálogo.").assertIsDisplayed()
        rule.onNodeWithText("reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun conCopiaLocalUnFalloSoloAvisaYDejaLaLista() {
        mostrar(conLista.copy(errorSincro = ErrorDeCatalogo.SinConexion()))

        rule.onNodeWithText("Estás sin conexión. Mostrando los ejercicios guardados.").assertIsDisplayed()
        rule.onNodeWithText("Press de banca plano con barra").assertIsDisplayed()
    }

    @Test
    fun mientrasCargaLaPrimeraVezMuestraElMensajeDeEspera() {
        mostrar(SelectorEjerciciosUiState())

        rule.onNodeWithText("Buscando ejercicios…").assertIsDisplayed()
    }

    @Test
    fun conElCatalogoVacioLoDice() {
        mostrar(
            SelectorEjerciciosUiState(ejercicios = emptyList(), hayCopiaLocal = false, sincronizoAlgunaVez = true),
        )

        rule.onNodeWithText("El catálogo está vacío").assertIsDisplayed()
    }
}
