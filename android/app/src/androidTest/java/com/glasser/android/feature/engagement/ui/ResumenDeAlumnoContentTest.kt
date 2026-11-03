package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El resumen semanal de un alumno visto por el coach: los textos en tercera persona y sus estados (engagement.md 6.2). */
@RunWith(AndroidJUnit4::class)
class ResumenDeAlumnoContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val ultimaCerrada = LocalDate.of(2026, 10, 26)
    private val ahora = Instant.parse("2026-11-03T12:00:00Z")

    private fun resumen(
        entrenamientos: Int = 4,
        registradas: Int = 17,
        asignadas: Int = 21,
        adherencia: Long? = 81,
        peso: Long? = -80,
    ) = ResumenSemanal(
        alumnoId = "a-1",
        semanaInicio = ultimaCerrada,
        semanaFin = ultimaCerrada.plusDays(6),
        entrenamientos = entrenamientos,
        series = if (entrenamientos == 0) 0 else 18,
        volumenCentesimasKg = if (entrenamientos == 0) 0 else 1_245_000,
        comidasRegistradas = registradas,
        comidasAsignadas = asignadas,
        adherenciaCentesimas = adherencia,
        rachaAlCierre = 5,
        variacionPesoCentesimasKg = peso,
        calculadoEn = Instant.parse("2026-11-02T11:14:00Z"),
        actualizadoEn = Instant.parse("2026-11-03T09:00:00Z"),
    )

    private fun estado(contenido: ContenidoDeSemana, nombre: String? = "Julia Pérez") =
        ResumenDeAlumnoUiState(TuSemanaUiState(ultimaCerrada, ultimaCerrada, contenido), nombre)

    private fun mostrar(
        state: ResumenDeAlumnoUiState,
        fontScale: Float = 1f,
        anchoDp: Int? = null,
        onVolver: () -> Unit = {},
        onReintentar: () -> Unit = {},
    ) {
        rule.setContent {
            Tema(fontScale) {
                Box(if (anchoDp != null) Modifier.requiredWidth(anchoDp.dp) else Modifier) {
                    ResumenDeAlumnoContent(state, onVolver, {}, {}, onReintentar, ahora)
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
    fun elTituloEsElNombreConElEncabezadoResumenSemanal() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Julia Pérez").assertIsDisplayed()
        rule.onNodeWithText("Resumen semanal").assertIsDisplayed()
        rule.onNodeWithText("26 oct al 1 nov").assertIsDisplayed()
    }

    @Test
    fun losTextosEstanEnTerceraPersona() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Entrenó", substring = true).assertIsDisplayed()
        rule.onNodeWithText("17 de 21 comidas asignadas registradas").assertIsDisplayed()
        rule.onNodeWithText("Bajó 0,8 kg").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Entrenaste", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("Bajaste", substring = true).assertCountEquals(0)
    }

    @Test
    fun noMuestraLaLineaDeRegistrosSinEnviarDelAlumno() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onAllNodesWithText("Tenés registros sin enviar", substring = true).assertCountEquals(0)
    }

    @Test
    fun siempreDiceCuandoSeCalculo() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Calculado el", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun semanaSinActividadYPesoNullSeDicenSinJuicio() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(entrenamientos = 0, registradas = 0, adherencia = 0, peso = null))))

        rule.onNodeWithText("Esta semana no hubo registros.").assertIsDisplayed()
        rule.onNodeWithText("Sin datos de peso esta semana.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sinComidasAsignadasUsaLaTerceraPersona() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen(registradas = 0, asignadas = 0, adherencia = null))))

        rule.onNodeWithText("No tenía comidas asignadas esta semana.").assertIsDisplayed()
    }

    @Test
    fun vacioDiceDeQuienEsYCuandoVaAAparecer() {
        mostrar(estado(ContenidoDeSemana.SinResumenTodavia))

        rule.onNodeWithText("Todavía no hay resumen de Julia Pérez").assertIsDisplayed()
        rule.onNodeWithText("Va a aparecer cuando termine su primera semana completa.").assertIsDisplayed()
        rule.onAllNodesWithText("Semana anterior").assertCountEquals(0)
    }

    @Test
    fun sinNombreUsaEsteAlumnoYElEncabezadoComoTitulo() {
        mostrar(estado(ContenidoDeSemana.SinResumenTodavia, nombre = null))

        rule.onNodeWithText("Resumen semanal").assertIsDisplayed()
        rule.onNodeWithText("Todavía no hay resumen de este alumno").assertIsDisplayed()
    }

    @Test
    fun sinConsentimientoNoOfreceUnaAccionDelAlumno() {
        mostrar(estado(ContenidoDeSemana.SinConsentimiento))

        rule.onNodeWithText("Julia Pérez todavía no aceptó el uso de sus datos de salud.").assertIsDisplayed()
        rule.onAllNodesWithText("Revisar consentimiento").assertCountEquals(0)
    }

    @Test
    fun alumnoNoDisponibleOfreceVolverYNoMuestraNavegacion() {
        var volvio = 0
        mostrar(estado(ContenidoDeSemana.NoDisponible), onVolver = { volvio++ })

        rule.onNodeWithText("No encontramos a este alumno.").assertIsDisplayed()
        rule.onAllNodesWithText("Semana anterior").assertCountEquals(0)
        rule.onNodeWithText("Volver").performClick()

        assertEquals(1, volvio)
    }

    @Test
    fun sinConexionYSinCopiaOfreceReintentar() {
        var reintentos = 0
        mostrar(estado(ContenidoDeSemana.SinConexion), onReintentar = { reintentos++ })

        rule.onNodeWithText("Sin conexión. No pudimos traer el resumen de esta semana.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun laNavegacionDeSemanasFuncionaComoEnElAlumno() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())))

        rule.onNodeWithText("Semana siguiente").assertIsNotEnabled()
        rule.onNodeWithText("Semana anterior").assertIsEnabled()
        rule.onNodeWithText("Es la última semana cerrada.").assertIsDisplayed()
    }

    @Test
    fun conFuenteDel200PorCientoA320dpNadaSeCortaYLaNavegacionEsAlcanzable() {
        mostrar(estado(ContenidoDeSemana.Resumen(resumen())), fontScale = 2f, anchoDp = 320)

        rule.onNodeWithText("Peso").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Semana anterior").performScrollTo().assertIsDisplayed()
    }
}
