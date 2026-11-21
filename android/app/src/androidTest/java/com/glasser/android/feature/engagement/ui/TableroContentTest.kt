package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.testutil.assertAreaTactilDe48dp
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El tablero del coach: todos sus estados de engagement.md 6.3. */
@RunWith(AndroidJUnit4::class)
class TableroContentTest {

    @get:Rule
    val rule = createComposeRule()

    // El martes 3 de noviembre de 2026.
    private val ahora = Instant.parse("2026-11-03T15:00:00Z")

    private fun alerta(id: String) = Alerta(
        id = id,
        alumnoId = "a-1",
        tipo = TipoDeAlerta.INACTIVIDAD,
        estado = EstadoDeAlerta.ABIERTA,
        semanaInicio = LocalDate.of(2026, 11, 2),
        creadaEn = ahora,
        vistaEn = null,
        valor = 5,
    )

    private val julia = AlumnoEnTablero(
        alumnoId = "a-1",
        nombre = "Julia Pérez",
        entrenamientosSemana = 0,
        adherenciaCentesimas = 20,
        rachaActual = 0,
        ultimaActividad = LocalDate.of(2026, 10, 29),
        inactivo = true,
        alertasAbiertas = listOf(alerta("al-1"), alerta("al-2")),
    )

    private val tomas = AlumnoEnTablero(
        alumnoId = "a-2",
        nombre = "Tomás Medina",
        entrenamientosSemana = 3,
        adherenciaCentesimas = 85,
        rachaActual = 5,
        ultimaActividad = LocalDate.of(2026, 11, 3),
        inactivo = false,
        alertasAbiertas = emptyList(),
    )

    private fun mostrar(
        state: TableroUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onAlumnoClick: (String) -> Unit = {},
        onVerAlumnos: () -> Unit = {},
        onReintentar: () -> Unit = {},
        onCerrarSesion: () -> Unit = {},
        onCancelarCierre: () -> Unit = {},
        onConfirmarCierre: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    TableroContent(
                        state, onAlumnoClick, onVerAlumnos, onReintentar, ahora, barraInferior = {},
                        onCerrarSesion = onCerrarSesion, onCancelarCierre = onCancelarCierre, onConfirmarCierre = onConfirmarCierre,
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

    private fun conAlumnos(paraMirar: List<AlumnoEnTablero>, alDia: List<AlumnoEnTablero>) = TableroUiState(
        contenido = ContenidoDeTablero.Alumnos(paraMirar, alDia),
        actualizadoEn = Instant.parse("2026-11-03T14:59:00Z"),
        actualizando = false,
    )

    @Test
    fun muestraLosGruposYLasFilasConSusDatos() {
        mostrar(conAlumnos(listOf(julia), listOf(tomas)))

        rule.onNodeWithText("Tablero").assertIsDisplayed()
        rule.onNodeWithText("Para mirar (1)").assertIsDisplayed()
        rule.onNodeWithText("Al día (1)").assertIsDisplayed()
        rule.onNodeWithText("Julia Pérez", substring = true).assertIsDisplayed()
        rule.onNodeWithText("No entrenó esta semana", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Tomás Medina", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Entrenó 3 veces esta semana", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Última actividad: hoy", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elInactivoSeDestacaConChipConTextoYElContadorDeAlertas() {
        mostrar(conAlumnos(listOf(julia), emptyList()))

        rule.onNodeWithText("Sin actividad", substring = true).assertIsDisplayed()
        rule.onNodeWithText("2 alertas", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Última actividad: hace 5 días", substring = true).assertIsDisplayed()
    }

    @Test
    fun cadaFilaSeLeeEnUnSoloFocoConTodaLaInformacion() {
        mostrar(conAlumnos(listOf(julia), emptyList()))

        rule.onNodeWithContentDescription(
            "Julia Pérez, Sin actividad, 2 alertas abiertas, No entrenó esta semana, Adherencia 20 por ciento, " +
                "Sin racha, Última actividad: hace 5 días",
        ).assertIsDisplayed()
    }

    @Test
    fun sinAdherenciaDiceSinPlanYNoCeroPorCiento() {
        mostrar(conAlumnos(emptyList(), listOf(tomas.copy(adherenciaCentesimas = null))))

        rule.onNodeWithText("Sin plan de alimentación", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Adherencia 0 %", substring = true).assertCountEquals(0)
    }

    @Test
    fun sinActividadTodaviaDiceTodaviaNoEntrenoYNoLlevaChipSiNoEstaInactivo() {
        mostrar(conAlumnos(emptyList(), listOf(tomas.copy(ultimaActividad = null, rachaActual = 0, entrenamientosSemana = 0))))

        rule.onNodeWithText("Todavía no entrenó", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Sin actividad", substring = false).assertCountEquals(0)
    }

    @Test
    fun todosAlDiaNoDibujaParaMirarYLoDice() {
        mostrar(conAlumnos(emptyList(), listOf(tomas)))

        rule.onNodeWithText("Todos tus alumnos están al día.").assertIsDisplayed()
        rule.onAllNodesWithText("Para mirar", substring = true).assertCountEquals(0)
    }

    @Test
    fun tocarUnaFilaAbreElDetalleDeEseAlumno() {
        var abierto: String? = null
        mostrar(conAlumnos(listOf(julia), listOf(tomas)), onAlumnoClick = { abierto = it })

        rule.onNodeWithText("Julia Pérez", substring = true).performClick()

        assertEquals("a-1", abierto)
    }

    @Test
    fun laFilaTieneAreaTactilDeAlMenos48dp() {
        mostrar(conAlumnos(listOf(julia), emptyList()))

        rule.onNodeWithText("Julia Pérez", substring = true).assertAreaTactilDe48dp()
    }

    @Test
    fun elTableroNoMuestraPesoNiDatosDeSalud() {
        mostrar(conAlumnos(listOf(julia), listOf(tomas)))

        rule.onAllNodesWithText("kg", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("peso", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    @Test
    fun sinAlumnosMuestraElVacioConLaAccionParaVerAlumnos() {
        var verAlumnos = 0
        mostrar(TableroUiState(contenido = ContenidoDeTablero.Vacio, actualizando = false), onVerAlumnos = { verAlumnos++ })

        rule.onNodeWithText("Todavía no tenés alumnos activos con consentimiento").assertIsDisplayed()
        rule.onNodeWithText("Ver alumnos").performClick()

        assertEquals(1, verAlumnos)
    }

    @Test
    fun cargandoSinCopiaMuestraElEsqueleto() {
        mostrar(TableroUiState())

        rule.onNodeWithText("Tablero").assertIsDisplayed()
        rule.onAllNodesWithText("Julia Pérez", substring = true).assertCountEquals(0)
    }

    @Test
    fun sinConexionYSinCopiaOfreceReintentar() {
        var reintentos = 0
        mostrar(
            TableroUiState(contenido = ContenidoDeTablero.SinConexion, actualizando = false),
            onReintentar = { reintentos++ },
        )

        rule.onNodeWithText("Sin conexión. No pudimos traer tu tablero.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun sinConexionConCopiaDejaLaListaYAvisaLosUltimosDatos() {
        mostrar(conAlumnos(emptyList(), listOf(tomas)).copy(aviso = AvisoDeTablero.SinConexion))

        rule.onNodeWithText("Estás sin conexión. Mostrando los últimos datos.").assertIsDisplayed()
        rule.onNodeWithText("Actualizado hace 1 min").assertIsDisplayed()
        rule.onNodeWithText("Tomás Medina", substring = true).assertIsDisplayed()
    }

    @Test
    fun errorSinCopiaMuestraElBannerYReintentar() {
        mostrar(TableroUiState(contenido = ContenidoDeTablero.Error, actualizando = false))

        rule.onNodeWithText("No pudimos cargar el tablero. Probá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun conFuenteDel200PorCientoA320dpElNombreNoSeTruncaYTodoEsAlcanzable() {
        val larga = julia.copy(nombre = "María Emilia Fernández de la Vega")
        mostrar(conAlumnos(listOf(larga), listOf(tomas)), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("María Emilia Fernández de la Vega", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Tomás Medina", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Racha 5 días", substring = true).performScrollTo().assertIsDisplayed()
    }
}
