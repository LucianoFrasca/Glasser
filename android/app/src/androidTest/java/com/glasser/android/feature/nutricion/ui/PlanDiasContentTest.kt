package com.glasser.android.feature.nutricion.ui

import androidx.compose.material3.SnackbarHostState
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
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DetalleDeValidacionPlan
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla A del constructor del plan: precarga, bloqueos de Guardar, marcas y errores (estados 03 a 31). */
@RunWith(AndroidJUnit4::class)
class PlanDiasContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val yogur = Alimento(
        id = "a-yogur",
        nombre = "Yogur natural",
        marca = null,
        codigoBarras = null,
        fuente = FuenteDeAlimento.GLOBAL,
        porciones = listOf(Porcion("p-pote", "Pote 200 g", 20_000, Macros(10_000, 1_000, 1_500, 0), base = true)),
    )

    /** Lunes con "Desayuno" (yogur x 1,5): 150 kcal, P 15, C 22,5, G 0. */
    private val lunes = BorradorPlan().agregarDia(DiaDeLaSemana.LUNES).agregarComida(DiaDeLaSemana.LUNES, "Desayuno").let { b ->
        b.agregarAlimento(DiaDeLaSemana.LUNES, b.dia(DiaDeLaSemana.LUNES)!!.comidas.single().clave, yogur, yogur.porciones.first(), 150)
    }

    private fun conBase(borrador: BorradorPlan) = borrador.copy(base = borrador.dias)

    private fun estado(
        borrador: BorradorPlan = BorradorPlan(),
        precarga: PrecargaPlan = PrecargaPlan.Lista,
        versionVigente: Int? = null,
        guardado: EstadoDeGuardadoPlan = EstadoDeGuardadoPlan.Inactivo,
        conflicto: Boolean = false,
        selectorDeDia: SelectorDeDia? = null,
    ) = ConstructorPlanUiState(
        nombreAlumno = "Tomás Medina",
        precarga = precarga,
        borrador = borrador,
        versionVigente = versionVigente,
        vigenteDesde = versionVigente?.let { Instant.parse("2026-10-12T15:00:00Z") },
        guardado = guardado,
        conflicto = conflicto,
        selectorDeDia = selectorDeDia,
    )

    private fun mostrar(
        state: ConstructorPlanUiState,
        mostrarDescartar: Boolean = false,
        onAgregarDia: () -> Unit = {},
        onElegirDiaParaAgregar: (DiaDeLaSemana) -> Unit = {},
        onCopiarDia: (DiaDeLaSemana) -> Unit = {},
        onAlternarDestino: (DiaDeLaSemana) -> Unit = {},
        onConfirmarCopia: () -> Unit = {},
        onQuitarDia: (DiaDeLaSemana) -> Unit = {},
        onDescartar: () -> Unit = {},
        onGuardar: () -> Unit = {},
        onRecargar: () -> Unit = {},
        onReintentarCarga: () -> Unit = {},
        onVolverAAlumnos: () -> Unit = {},
    ) {
        rule.setContent {
            GlasserTheme {
                PlanDiasContent(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    mostrarDescartar = mostrarDescartar,
                    onVolver = {},
                    onAgregarDia = onAgregarDia,
                    onElegirDiaParaAgregar = onElegirDiaParaAgregar,
                    onAbrirDia = {},
                    onCopiarDia = onCopiarDia,
                    onAlternarDestino = onAlternarDestino,
                    onConfirmarCopia = onConfirmarCopia,
                    onCerrarSelector = {},
                    onQuitarDia = onQuitarDia,
                    onConfirmarQuitarDia = {},
                    onCancelarQuitarDia = {},
                    onSeguirEditando = {},
                    onDescartar = onDescartar,
                    onGuardar = onGuardar,
                    onRecargar = onRecargar,
                    onReintentarCarga = onReintentarCarga,
                    onVolverAAlumnos = onVolverAAlumnos,
                )
            }
        }
    }

    @Test
    fun sinPlanNoEsUnErrorYExplicaPorQueNoSePuedeGuardar() {
        var agregados = 0
        mostrar(estado(), onAgregarDia = { agregados++ })

        rule.onNodeWithText("Plan de Tomás Medina").assertIsDisplayed()
        rule.onNodeWithText("Todavía no hay días").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsNotEnabled()
        rule.onNodeWithText("Agregá al menos un día para guardar.").assertIsDisplayed()

        rule.onNodeWithText("Agregar día").performClick()
        assertEquals(1, agregados)
    }

    @Test
    fun mientrasCargaMuestraElTextoDeCarga() {
        mostrar(estado(precarga = PrecargaPlan.Cargando))

        rule.onNodeWithText("Cargando el plan…").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertDoesNotExist()
    }

    @Test
    fun sinConexionEnLaPrecargaNoSeAbreEnBlancoYReintenta() {
        var reintentos = 0
        mostrar(estado(precarga = PrecargaPlan.Error(sinConexion = true)), onReintentarCarga = { reintentos++ })

        rule.onNodeWithText("Estás sin conexión. Conectate para armar el plan de Tomás Medina.").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertDoesNotExist()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun alumnoNoDisponibleOfreceVolverAMisAlumnos() {
        var volvio = 0
        mostrar(estado(precarga = PrecargaPlan.AlumnoNoDisponible), onVolverAAlumnos = { volvio++ })

        rule.onNodeWithText("Alumno no disponible").assertIsDisplayed()
        rule.onNodeWithText("Volver a mis alumnos").performClick()

        assertEquals(1, volvio)
    }

    @Test
    fun conPlanSinCambiosMuestraLaVersionElDiaConSusTotalesYBloqueaGuardar() {
        mostrar(estado(borrador = conBase(lunes), versionVigente = 3))

        rule.onNodeWithText("Versión 3 · vigente desde el 12/10/2026").assertIsDisplayed()
        rule.onNodeWithText("1 día · 1 comida").assertIsDisplayed()
        rule.onNodeWithText("Lunes").assertIsDisplayed()
        rule.onNodeWithText("1 comida · 150 kcal").assertIsDisplayed()
        rule.onNodeWithText("P 15 · C 22,5 · G 0").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsNotEnabled()
        rule.onNodeWithText("No hay cambios para guardar.").assertIsDisplayed()
    }

    @Test
    fun conCambiosValidosGuardarEstaHabilitadoDiceLaVersionNuevaYGuarda() {
        var guardados = 0
        mostrar(
            estado(borrador = lunes.copy(base = emptyList()), versionVigente = 3),
            onGuardar = { guardados++ },
        )

        rule.onNodeWithText("Se guarda como versión 4. Lo que Tomás Medina ya registró no cambia.").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsEnabled().performClick()

        assertEquals(1, guardados)
    }

    @Test
    fun unaComidaIncompletaMarcaElDiaYBloqueaGuardarConSuCausa() {
        val incompleto = BorradorPlan().agregarDia(DiaDeLaSemana.LUNES).agregarComida(DiaDeLaSemana.LUNES)
        mostrar(estado(borrador = incompleto))

        rule.onNodeWithText("Revisá este día").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsNotEnabled()
        rule.onNodeWithText("Completá las comidas marcadas para guardar.").assertIsDisplayed()
    }

    @Test
    fun unPlanSinNingunaComidaPideCargarAlMenosUna() {
        mostrar(estado(borrador = BorradorPlan().agregarDia(DiaDeLaSemana.MIERCOLES)))

        rule.onNodeWithText("Sin comidas · 0 kcal").assertIsDisplayed()
        rule.onNodeWithText("Cargá al menos una comida para guardar.").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsNotEnabled()
    }

    @Test
    fun conSieteDiasAgregarDiaSeDeshabilitaYLoExplica() {
        val completo = DiaDeLaSemana.entries.fold(BorradorPlan()) { b, dia -> b.agregarDia(dia) }
        mostrar(estado(borrador = completo))

        rule.onNodeWithText("Agregar día").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Un plan puede tener hasta 7 días.").assertIsDisplayed()
    }

    @Test
    fun copiarYQuitarSeExponenConSuDiaYAvisanAlViewModel() {
        val copiados = mutableListOf<DiaDeLaSemana>()
        val quitados = mutableListOf<DiaDeLaSemana>()
        mostrar(estado(borrador = conBase(lunes)), onCopiarDia = { copiados += it }, onQuitarDia = { quitados += it })

        rule.onNodeWithContentDescription("Copiar el Lunes a otros días").performClick()
        rule.onNodeWithContentDescription("Quitar el Lunes").performClick()

        assertEquals(listOf(DiaDeLaSemana.LUNES), copiados)
        assertEquals(listOf(DiaDeLaSemana.LUNES), quitados)
    }

    @Test
    fun laHojaDeAgregarDiaSoloOfreceLosDiasLibres() {
        val elegidos = mutableListOf<DiaDeLaSemana>()
        mostrar(
            estado(borrador = conBase(lunes), selectorDeDia = SelectorDeDia.Agregar),
            onElegirDiaParaAgregar = { elegidos += it },
        )

        rule.onNodeWithText("Elegí un día").assertIsDisplayed()
        rule.onNodeWithText("Martes").performClick()

        assertEquals(listOf(DiaDeLaSemana.MARTES), elegidos)
    }

    @Test
    fun laHojaDeCopiarAvisaQueUnDiaOcupadoSeReemplazaYMuestraLaCantidad() {
        val conMartes = lunes.copiarDia(DiaDeLaSemana.LUNES, setOf(DiaDeLaSemana.MARTES))
        var confirmados = 0
        mostrar(
            estado(
                borrador = conBase(conMartes),
                selectorDeDia = SelectorDeDia.Copiar(DiaDeLaSemana.LUNES, setOf(DiaDeLaSemana.MARTES, DiaDeLaSemana.JUEVES)),
            ),
            onConfirmarCopia = { confirmados++ },
        )

        rule.onNodeWithText("Tiene 1 comida: se reemplaza").assertIsDisplayed()
        rule.onNodeWithText("Copiar a 2 días").assertIsEnabled().performClick()

        assertEquals(1, confirmados)
    }

    @Test
    fun sinDestinosElegidosCopiarEstaDeshabilitado() {
        mostrar(estado(borrador = conBase(lunes), selectorDeDia = SelectorDeDia.Copiar(DiaDeLaSemana.LUNES)))

        rule.onNodeWithText("Copiar").assertIsNotEnabled()
    }

    @Test
    fun sinConexionAlGuardarMuestraElAvisoYGuardarSigueHabilitado() {
        mostrar(
            estado(borrador = lunes.copy(base = emptyList()), guardado = EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.SinConexion)),
        )

        rule.onNodeWithText("Estás sin conexión. Conectate y guardá de nuevo.").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsEnabled()
    }

    @Test
    fun unConflictoAvisaDeshabilitaGuardarYRecargaConUnToque() {
        var recargas = 0
        mostrar(
            estado(borrador = lunes.copy(base = emptyList()), versionVigente = 3, conflicto = true),
            onRecargar = { recargas++ },
        )

        rule.onNodeWithText("El plan cambió").assertIsDisplayed()
        rule.onNodeWithText("El plan cambió. Recargalo para seguir.").assertIsDisplayed()
        rule.onNodeWithText("Guardar plan").assertIsNotEnabled()
        rule.onNodeWithText("Lunes").assertIsDisplayed()
        rule.onNodeWithText("Recargar").performClick()

        assertEquals(1, recargas)
    }

    @Test
    fun unaValidacionDelServidorMarcaElDiaYListaHastaTresProblemas() {
        val comida = lunes.dia(DiaDeLaSemana.LUNES)!!.comidas.single().clave
        val detalles = listOf("Uno", "Dos", "Tres", "Cuatro").map { DetalleDeValidacionPlan(DiaDeLaSemana.LUNES, comida, null, it) }
        mostrar(
            estado(
                borrador = lunes.copy(base = emptyList()),
                guardado = EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.Validacion("Plan inválido", detalles)),
            ),
        )

        rule.onNodeWithText("Revisá el plan antes de guardarlo.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Lunes · Desayuno: Uno", substring = true).assertIsDisplayed()
        rule.onNodeWithText("y 1 más", substring = true).assertIsDisplayed()
    }

    @Test
    fun salirConCambiosPreguntaAntesDeDescartar() {
        var descartados = 0
        mostrar(estado(borrador = lunes.copy(base = emptyList())), mostrarDescartar = true, onDescartar = { descartados++ })

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithText("Seguir editando").assertIsDisplayed()
        rule.onNodeWithText("Descartar").performClick()

        assertEquals(1, descartados)
    }
}
