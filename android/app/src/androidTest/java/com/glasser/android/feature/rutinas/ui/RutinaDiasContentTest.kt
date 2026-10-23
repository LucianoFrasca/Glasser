package com.glasser.android.feature.rutinas.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.DetalleDeValidacion
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla A del constructor: precarga, estados, acciones por día y guardado. */
@RunWith(AndroidJUnit4::class)
class RutinaDiasContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val press = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

    private val conDos = ConstructorRutinaUiState(
        nombreAlumno = "Tomás Medina",
        precarga = PrecargaRutina.Lista,
        borrador = BorradorRutina(
            listOf(
                BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(press))),
                BorradorDia("Día 2"),
            ),
        ),
    )

    private fun mostrar(
        state: ConstructorRutinaUiState,
        mostrarDescartar: Boolean = false,
        onAgregarDia: () -> Unit = {},
        onMoverDia: (Int, Int) -> Unit = { _, _ -> },
        onQuitarDia: (Int) -> Unit = {},
        onConfirmarQuitarDia: () -> Unit = {},
        onDescartar: () -> Unit = {},
        onGuardar: () -> Unit = {},
        onReintentarCarga: () -> Unit = {},
        onVolverAAlumnos: () -> Unit = {},
    ) {
        rule.setContent {
            Tema {
                RutinaDiasContent(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    mostrarDescartar = mostrarDescartar,
                    onVolver = {},
                    onAgregarDia = onAgregarDia,
                    onAbrirDia = {},
                    onMoverDia = onMoverDia,
                    onQuitarDia = onQuitarDia,
                    onConfirmarQuitarDia = onConfirmarQuitarDia,
                    onCancelarQuitarDia = {},
                    onSeguirEditando = {},
                    onDescartar = onDescartar,
                    onGuardar = onGuardar,
                    onReintentarCarga = onReintentarCarga,
                    onVolverAAlumnos = onVolverAAlumnos,
                )
            }
        }
    }

    @Composable
    private fun Tema(content: @Composable () -> Unit) = GlasserTheme { content() }

    @Test
    fun sinDiasExplicaPorQueNoSePuedeGuardarYOfreceAgregarUno() {
        var agregados = 0
        mostrar(
            ConstructorRutinaUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaRutina.Lista, versionVigente = 2),
            onAgregarDia = { agregados++ },
        )

        rule.onNodeWithText("Rutina de Tomás Medina").assertIsDisplayed()
        rule.onNodeWithText("Todavía no hay días").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsNotEnabled()
        rule.onNodeWithText("Agregá al menos un día para guardar.").assertIsDisplayed()

        rule.onNodeWithText("Agregá un día").performClick()
        assertEquals(1, agregados)
    }

    @Test
    fun sinRutinaAsignadaNoEsUnErrorYOfreceArmarLaPrimera() {
        var agregados = 0
        mostrar(
            ConstructorRutinaUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaRutina.Lista),
            onAgregarDia = { agregados++ },
        )

        rule.onNodeWithText("Sin rutina asignada").assertIsDisplayed()
        rule.onNodeWithText("Tomás Medina todavía no tiene rutina. Armá la primera.").assertIsDisplayed()
        rule.onNodeWithText("Armá la rutina").performClick()

        assertEquals(1, agregados)
    }

    @Test
    fun mientrasCargaMuestraElTextoDeCarga() {
        mostrar(ConstructorRutinaUiState(nombreAlumno = "Tomás Medina"))

        rule.onNodeWithText("Cargando la rutina…").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertDoesNotExist()
    }

    @Test
    fun sinConexionEnLaPrecargaMuestraElErrorYReintenta() {
        var reintentos = 0
        mostrar(
            ConstructorRutinaUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaRutina.Error(sinConexion = true)),
            onReintentarCarga = { reintentos++ },
        )

        rule.onNodeWithText("Estás sin conexión. Conectate para armar la rutina de Tomás Medina.").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertDoesNotExist()
        rule.onNodeWithText("reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun unErrorComunDeLaPrecargaTieneSuPropioTexto() {
        mostrar(ConstructorRutinaUiState(precarga = PrecargaRutina.Error(sinConexion = false)))

        rule.onNodeWithText("No pudimos cargar la rutina. Probá de nuevo.").assertIsDisplayed()
    }

    @Test
    fun alumnoNoDisponibleOfreceVolverAMisAlumnos() {
        var vueltas = 0
        mostrar(
            ConstructorRutinaUiState(precarga = PrecargaRutina.AlumnoNoDisponible),
            onVolverAAlumnos = { vueltas++ },
        )

        rule.onNodeWithText("Este alumno ya no está disponible").assertIsDisplayed()
        rule.onNodeWithText("Volver a mis alumnos").performClick()

        assertEquals(1, vueltas)
    }

    @Test
    fun conRutinaPreviaMuestraLaVersionVigenteYLaAyudaDelGuardado() {
        mostrar(
            conDos.copy(
                versionVigente = 3,
                vigenteDesde = Instant.parse("2026-10-12T15:00:00Z"),
                base = BorradorRutina(listOf(BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(press))))),
            ),
        )

        rule.onNodeWithText("Versión 3 · vigente desde el 12/10/2026").assertIsDisplayed()
        rule.onNodeWithText("Se guarda como versión 4. Lo que Tomás Medina ya registró no cambia.").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsEnabled()
    }

    @Test
    fun sinCambiosGuardarEstaDeshabilitadoYLoExplica() {
        mostrar(conDos.copy(versionVigente = 3, base = conDos.borrador))

        rule.onNodeWithText("Guardar rutina").assertIsNotEnabled()
        rule.onNodeWithText("No hay cambios para guardar.").assertIsDisplayed()
    }

    @Test
    fun sinConexionAlGuardarElBotonSigueHabilitadoParaReintentar() {
        var guardados = 0
        mostrar(
            conDos.copy(guardado = EstadoDeGuardado.Fallo(ErrorDeGuardado.SinConexion)),
            onGuardar = { guardados++ },
        )

        rule.onNodeWithText("Estás sin conexión. Conectate y guardá de nuevo: tu borrador sigue acá.", substring = true)
            .assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsEnabled().performClick()

        assertEquals(1, guardados)
    }

    @Test
    fun mientrasGuardaSeBloqueanLasAccionesDeLosDias() {
        mostrar(conDos.copy(guardado = EstadoDeGuardado.Guardando))

        rule.onNodeWithContentDescription("Bajar el Día 1").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Quitar el Día 1").assertIsNotEnabled()
        rule.onNodeWithText("Agregá un día").assertIsNotEnabled()
    }

    @Test
    fun unRechazoDelServidorMarcaElDiaYListaElProblemaConSuMensaje() {
        val detalle = DetalleDeValidacion(
            dia = 0,
            ejercicio = 0,
            campo = null,
            mensaje = "Las series tienen que ser entre 1 y 10.",
        )
        mostrar(
            conDos.copy(
                guardado = EstadoDeGuardado.Fallo(ErrorDeGuardado.Validacion("Revisá la rutina.", listOf(detalle))),
                diasConProblemaDelServidor = setOf(0),
            ),
        )

        rule.onNodeWithText("Revisá este día").assertIsDisplayed()
        rule.onNodeWithText("Día 1, Press de banca plano con barra: Las series tienen que ser entre 1 y 10.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun siElAlumnoYaNoEstaAlGuardarUnDialogoSoloDejaVolver() {
        var vueltas = 0
        mostrar(
            conDos.copy(guardado = EstadoDeGuardado.Fallo(ErrorDeGuardado.AlumnoNoDisponible)),
            onVolverAAlumnos = { vueltas++ },
        )

        rule.onNodeWithText("Este alumno ya no está disponible").assertIsDisplayed()
        rule.onNodeWithText("Volver a mis alumnos").performClick()

        assertEquals(1, vueltas)
    }

    @Test
    fun conDiasMuestraResumenNombreYChipDeDiaSinEjercicios() {
        mostrar(conDos)

        rule.onNodeWithText("2 días · 1 ejercicio").assertIsDisplayed()
        rule.onNodeWithText("Día 1 · Pecho y tríceps").assertIsDisplayed()
        rule.onNodeWithText("Sin ejercicios").assertIsDisplayed()
        rule.onNodeWithText("Guardar rutina").assertIsEnabled()
    }

    @Test
    fun elPrimerDiaNoSePuedeSubirYElUltimoNoSePuedeBajar() {
        mostrar(conDos)

        rule.onNodeWithContentDescription("Subir el Día 1").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Bajar el Día 1").assertIsEnabled()
        rule.onNodeWithContentDescription("Subir el Día 2").assertIsEnabled()
        rule.onNodeWithContentDescription("Bajar el Día 2").assertIsNotEnabled()
    }

    @Test
    fun losBotonesDeLaTarjetaNoQuedanTapadosPorLaTarjetaClickeable() {
        val pedidos = mutableListOf<Pair<Int, Int>>()
        val quitados = mutableListOf<Int>()
        mostrar(conDos, onMoverDia = { indice, delta -> pedidos += indice to delta }, onQuitarDia = { quitados += it })

        rule.onNodeWithContentDescription("Bajar el Día 1").performClick()
        rule.onNodeWithContentDescription("Subir el Día 2").performClick()
        rule.onNodeWithContentDescription("Quitar el Día 2").performClick()

        assertEquals(listOf(0 to 1, 1 to -1), pedidos)
        assertEquals(listOf(1), quitados)
    }

    @Test
    fun conValidacionVisibleListaLosDiasSinEjercicios() {
        mostrar(conDos.copy(validacionVisible = true))

        rule.onNodeWithText("Revisá la rutina antes de guardarla.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("El Día 2 no tiene ejercicios.", substring = true).assertIsDisplayed()
    }

    @Test
    fun alLlegarASieteDiasElBotonDeAgregarSeDeshabilitaYLoExplica() {
        val sieteDias = ConstructorRutinaUiState(
            precarga = PrecargaRutina.Lista,
            borrador = BorradorRutina(List(7) { BorradorDia("Día ${it + 1}") }),
        )
        mostrar(sieteDias)

        rule.onNodeWithText("Agregá un día").assertIsNotEnabled()
        rule.onNodeWithText("Una rutina puede tener hasta 7 días.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun quitarUnDiaConEjerciciosPideConfirmacion() {
        var confirmados = 0
        mostrar(conDos.copy(diaPorQuitar = 0), onConfirmarQuitarDia = { confirmados++ })

        rule.onNodeWithText("¿Quitar el Día 1?").assertIsDisplayed()
        rule.onNodeWithText("Vas a perder el ejercicio que cargaste en este día.").assertIsDisplayed()
        rule.onNodeWithText("quitar día").performClick()

        assertEquals(1, confirmados)
    }

    @Test
    fun salirConCambiosOfreceSeguirEditandoODescartar() {
        var descartados = 0
        mostrar(conDos, mostrarDescartar = true, onDescartar = { descartados++ })

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithText("seguir editando").assertIsDisplayed()
        rule.onNodeWithText("descartar").performClick()

        assertEquals(1, descartados)
    }
}
