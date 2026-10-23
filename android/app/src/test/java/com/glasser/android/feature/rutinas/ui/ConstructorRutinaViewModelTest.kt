package com.glasser.android.feature.rutinas.ui

import app.cash.turbine.test
import com.glasser.android.feature.rutinas.domain.CampoEjercicio
import com.glasser.android.feature.rutinas.domain.DetalleDeValidacion
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeRutina
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.ESPALDA
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.FakeRutinaRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.PECHO
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.REMO
import com.glasser.android.testutil.alumnoActivo
import com.glasser.android.testutil.rutinaDePrueba
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConstructorRutinaViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alumnos = FakeAlumnoRepository()
    private val rutinas = FakeRutinaRepository()
    private val catalogo = FakeEjercicioRepository().apply {
        ponerCatalogo(listOf(PECHO, ESPALDA), listOf(PRESS_BANCA, APERTURAS, REMO))
    }
    private val viewModel = ConstructorRutinaViewModel(alumnos, rutinas, catalogo)

    private val estado get() = viewModel.uiState.value
    private val nombresDeDias get() = estado.borrador.dias.map { it.nombre }

    /** Agrega un día y le suma los [ejercicios] con los parámetros por defecto. */
    private fun diaConEjercicios(vararg ejercicios: Ejercicio) {
        viewModel.agregarDia()
        ejercicios.forEach {
            viewModel.elegirEjercicio(it)
            viewModel.confirmarFormulario()
        }
    }

    @Test
    fun `arranca sin dias ni cambios`() {
        assertTrue(estado.borrador.dias.isEmpty())
        assertFalse(estado.hayCambios)
        assertNull(estado.diaActual)
    }

    @Test
    fun `iniciar muestra el nombre del alumno`() = runTest(mainDispatcherRule.dispatcher) {
        alumnos.ponerAlumnos(listOf(alumnoActivo(id = "a1", nombre = "Tomás Medina")))

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals("Tomás Medina", estado.nombreAlumno)
    }

    @Test
    fun `agregar un dia crea Dia N, lo abre y hay cambios`() {
        assertTrue(viewModel.agregarDia())
        assertTrue(viewModel.agregarDia())

        assertEquals(listOf("Día 1", "Día 2"), nombresDeDias)
        assertEquals(1, estado.diaActual)
        assertTrue(estado.hayCambios)
    }

    @Test
    fun `no deja pasar de 7 dias`() {
        repeat(LimitesRutina.DIAS.last) { assertTrue(viewModel.agregarDia()) }

        assertFalse(estado.puedeAgregarDia)
        assertFalse(viewModel.agregarDia())
        assertEquals(LimitesRutina.DIAS.last, estado.borrador.dias.size)
    }

    @Test
    fun `el nombre por defecto elige un numero libre despues de quitar un dia`() {
        repeat(3) { viewModel.agregarDia() }
        viewModel.quitarDia(0)

        viewModel.agregarDia()

        assertEquals(listOf("Día 2", "Día 3", "Día 1"), nombresDeDias)
    }

    @Test
    fun `mover un dia lo intercambia con su vecino y respeta los bordes`() {
        repeat(3) { viewModel.agregarDia() }

        assertTrue(viewModel.moverDia(2, -1))
        assertEquals(listOf("Día 1", "Día 3", "Día 2"), nombresDeDias)
        assertTrue(viewModel.moverDia(0, 1))
        assertEquals(listOf("Día 3", "Día 1", "Día 2"), nombresDeDias)
        assertFalse(viewModel.moverDia(0, -1))
        assertFalse(viewModel.moverDia(2, 1))
        assertEquals(listOf("Día 3", "Día 1", "Día 2"), nombresDeDias)
    }

    @Test
    fun `quitar un dia sin ejercicios es inmediato, avisa y se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        repeat(2) { viewModel.agregarDia() }

        viewModel.eventos.test {
            viewModel.quitarDia(0)

            assertEquals(RutinaEvento.DiaQuitado, awaitItem())
            assertEquals(listOf("Día 2"), nombresDeDias)
            assertNull(estado.diaPorQuitar)

            viewModel.deshacerQuitar()
            assertEquals(listOf("Día 1", "Día 2"), nombresDeDias)
        }
    }

    @Test
    fun `quitar un dia con ejercicios pide confirmacion antes de quitarlo`() {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.quitarDia(0)
        assertEquals(0, estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.cancelarQuitarDia()
        assertNull(estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.quitarDia(0)
        viewModel.confirmarQuitarDia()
        assertTrue(estado.borrador.dias.isEmpty())
        assertNull(estado.diaPorQuitar)
    }

    @Test
    fun `deshacer deja de valer despues de otro cambio`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.quitarDia(0)

        viewModel.agregarDia()
        viewModel.deshacerQuitar()

        assertEquals(listOf("Día 2", "Día 1"), nombresDeDias)
    }

    @Test
    fun `abrir un dia deja su nombre en el campo salvo que sea el de por defecto`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(1)
        viewModel.onNombreDiaChange("Espalda")

        viewModel.abrirDia(0)
        assertEquals("", estado.nombreDiaTexto)
        viewModel.abrirDia(1)
        assertEquals("Espalda", estado.nombreDiaTexto)
    }

    @Test
    fun `tipear el nombre lo guarda en el dia y vaciarlo vuelve al nombre por defecto`() {
        viewModel.agregarDia()
        viewModel.onNombreDiaChange("Pecho y tríceps")
        assertEquals("Pecho y tríceps", nombresDeDias.single())

        viewModel.onNombreDiaChange("   ")

        assertEquals("Día 1", nombresDeDias.single())
        assertFalse(estado.nombreDiaRepetido)
    }

    @Test
    fun `detecta el nombre repetido y el demasiado largo`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(0)
        viewModel.onNombreDiaChange("piernas")
        viewModel.abrirDia(1)

        viewModel.onNombreDiaChange("Piernas")
        assertTrue(estado.nombreDiaRepetido)
        assertEquals(listOf(1), estado.diasConNombreInvalido)

        viewModel.onNombreDiaChange("x".repeat(LimitesRutina.NOMBRE_DIA_MAXIMO + 1))
        assertFalse(estado.nombreDiaRepetido)
        assertTrue(estado.nombreDiaDemasiadoLargo)
        assertEquals(listOf(1), estado.diasConNombreInvalido)
    }

    @Test
    fun `agregar un ejercicio con los valores por defecto lo suma al dia y cierra el formulario`() {
        viewModel.agregarDia()

        assertTrue(viewModel.elegirEjercicio(PRESS_BANCA))
        assertEquals(PRESS_BANCA, estado.formulario?.ejercicio)
        assertTrue(viewModel.confirmarFormulario())

        val ejercicio = estado.dia?.ejercicios?.single()
        assertEquals(PRESS_BANCA, ejercicio?.ejercicio)
        assertEquals(LimitesRutina.SERIES_INICIAL, ejercicio?.series)
        assertNull(ejercicio?.cargaSugeridaKg)
        assertNull(estado.formulario)
    }

    @Test
    fun `los parametros del formulario llegan al ejercicio`() {
        viewModel.agregarDia()
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.onSeriesChange(4)
        viewModel.onRepeticionesChange(8)
        viewModel.onDescansoChange(150)
        viewModel.onCargaChange("62,5")
        viewModel.onPideRirChange(true)

        viewModel.confirmarFormulario()

        val ejercicio = estado.dia?.ejercicios?.single()
        assertEquals(4, ejercicio?.series)
        assertEquals(8, ejercicio?.repeticionesMin)
        assertEquals(8, ejercicio?.repeticionesMax)
        assertEquals(150, ejercicio?.descansoSegundos)
        assertEquals(62.5, ejercicio?.cargaSugeridaKg)
        assertEquals(true, ejercicio?.pideRir)
    }

    @Test
    fun `con la carga invalida no se confirma el formulario`() {
        viewModel.agregarDia()
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.onCargaChange("1000")

        assertFalse(viewModel.confirmarFormulario())

        assertTrue(estado.dia?.ejercicios?.isEmpty() == true)
        assertEquals(PRESS_BANCA, estado.formulario?.ejercicio)
    }

    @Test
    fun `no deja elegir un ejercicio que ya esta en el dia`() {
        diaConEjercicios(PRESS_BANCA)

        assertFalse(viewModel.elegirEjercicio(PRESS_BANCA))

        assertNull(estado.formulario)
    }

    @Test
    fun `no deja pasar de 15 ejercicios por dia`() {
        viewModel.agregarDia()
        val grupo = GrupoMuscular("g", "Pecho")
        repeat(LimitesRutina.EJERCICIOS_POR_DIA.last) {
            assertTrue(viewModel.elegirEjercicio(Ejercicio("e$it", "Ejercicio $it", grupo)))
            assertTrue(viewModel.confirmarFormulario())
        }

        assertFalse(estado.puedeAgregarEjercicio)
        assertFalse(viewModel.elegirEjercicio(PRESS_BANCA))
    }

    @Test
    fun `editar un ejercicio precarga el formulario y guardar lo reemplaza en su lugar`() {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.editarEjercicio(0)
        assertTrue(estado.formulario?.esEdicion == true)
        viewModel.onSeriesChange(5)
        assertTrue(viewModel.confirmarFormulario())

        val ejercicios = estado.dia?.ejercicios.orEmpty()
        assertEquals(listOf(PRESS_BANCA, REMO), ejercicios.map { it.ejercicio })
        assertEquals(5, ejercicios[0].series)
        assertEquals(LimitesRutina.SERIES_INICIAL, ejercicios[1].series)
    }

    @Test
    fun `mover un ejercicio lo intercambia con su vecino`() {
        diaConEjercicios(PRESS_BANCA, REMO, APERTURAS)

        assertTrue(viewModel.moverEjercicio(2, -1))
        assertEquals(listOf(PRESS_BANCA, APERTURAS, REMO), estado.dia?.ejercicios?.map { it.ejercicio })
        assertFalse(viewModel.moverEjercicio(0, -1))
        assertFalse(viewModel.moverEjercicio(2, 1))
    }

    @Test
    fun `quitar un ejercicio avisa y se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        diaConEjercicios(PRESS_BANCA, REMO)

        viewModel.eventos.test {
            viewModel.quitarEjercicio(0)

            assertEquals(RutinaEvento.EjercicioQuitado, awaitItem())
            assertEquals(listOf(REMO), estado.dia?.ejercicios?.map { it.ejercicio })

            viewModel.deshacerQuitar()
            assertEquals(listOf(PRESS_BANCA, REMO), estado.dia?.ejercicios?.map { it.ejercicio })
        }
    }

    @Test
    fun `los problemas se muestran recien al salir de un dia y marcan los dias vacios`() {
        repeat(2) { viewModel.agregarDia() }
        viewModel.abrirDia(0)
        viewModel.elegirEjercicio(PRESS_BANCA)
        viewModel.confirmarFormulario()
        assertFalse(estado.validacionVisible)

        viewModel.cerrarDia()

        assertTrue(estado.validacionVisible)
        assertEquals(listOf(1), estado.diasSinEjercicios)
        assertEquals(1, estado.cantidadDeEjercicios)
    }

    // ---- Precarga ----

    @Test
    fun `mientras carga no se puede guardar ni se muestra una rutina`() {
        viewModel.iniciar("a1")

        assertEquals(PrecargaRutina.Cargando, estado.precarga)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `precarga la version vigente sin cambios y toma Dia N como sin nombre`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(
            rutinaDePrueba(
                version = 3,
                dias = listOf("día 1" to listOf(PRESS_BANCA, APERTURAS), "Espalda" to listOf(REMO)),
            ),
        )

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Lista, estado.precarga)
        assertEquals(listOf("Día 1", "Espalda"), nombresDeDias)
        assertEquals(3, estado.cantidadDeEjercicios)
        assertEquals(3, estado.versionVigente)
        assertEquals(listOf("a1"), rutinas.cargas)
        assertFalse(estado.hayCambios)
        assertFalse(estado.puedeGuardar)
        assertEquals(AyudaDeGuardado.SinCambios, estado.ayudaDeGuardado)
    }

    @Test
    fun `sin rutina asignada la precarga es un estado normal con borrador vacio`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Lista, estado.precarga)
        assertTrue(estado.borrador.dias.isEmpty())
        assertNull(estado.versionVigente)
        assertEquals(AyudaDeGuardado.SinDias, estado.ayudaDeGuardado)
    }

    @Test
    fun `sin conexion en la precarga no abre en blanco`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alCargar = { Result.failure(ErrorDeRutina.SinConexion()) }

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Error(sinConexion = true), estado.precarga)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `otros errores de la precarga son un error comun`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alCargar = { Result.failure(ErrorDeRutina.Inesperado()) }

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Error(sinConexion = false), estado.precarga)
    }

    @Test
    fun `un alumno ajeno o de baja muestra que no esta disponible`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alCargar = { Result.failure(ErrorDeRutina.AlumnoNoEncontrado()) }

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.AlumnoNoDisponible, estado.precarga)
    }

    @Test
    fun `la precarga pasa a error a los 10 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alCargar = { awaitCancellation() }

        viewModel.iniciar("a1")
        advanceTimeBy(9_000)
        assertEquals(PrecargaRutina.Cargando, estado.precarga)
        advanceTimeBy(1_500)

        assertEquals(PrecargaRutina.Error(sinConexion = false), estado.precarga)
    }

    @Test
    fun `reintentar la carga despues de un error precarga la rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alCargar = { Result.failure(ErrorDeRutina.SinConexion()) }
        viewModel.iniciar("a1")
        advanceUntilIdle()
        rutinas.alCargar = { Result.success(Unit) }
        rutinas.ponerRutina(rutinaDePrueba(version = 2))

        viewModel.reintentarCarga()
        assertEquals(PrecargaRutina.Cargando, estado.precarga)
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Lista, estado.precarga)
        assertEquals(2, estado.versionVigente)
        assertEquals(2, rutinas.cargas.size)
    }

    @Test
    fun `reintentar con la rutina cargada no pisa lo que se armo`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.iniciar("a1")
        advanceUntilIdle()
        viewModel.agregarDia()

        viewModel.reintentarCarga()
        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(1, rutinas.cargas.size)
        assertEquals(1, estado.borrador.dias.size)
    }

    @Test
    fun `si falta un ejercicio en el catalogo local lo sincroniza y precarga`() = runTest(mainDispatcherRule.dispatcher) {
        val nuevo = Ejercicio("e-nuevo", "Dominadas", ESPALDA)
        rutinas.ponerRutina(rutinaDePrueba(dias = listOf("Día 1" to listOf(nuevo))))
        catalogo.alSincronizar = {
            catalogo.ponerCatalogo(listOf(PECHO, ESPALDA), listOf(PRESS_BANCA, nuevo))
            Result.success(Unit)
        }

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Lista, estado.precarga)
        assertEquals(1, catalogo.sincronizacionesSolicitadas)
        assertEquals(nuevo, estado.borrador.dias.single().ejercicios.single().ejercicio)
    }

    @Test
    fun `si el catalogo sigue sin tener el ejercicio es un error de carga`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(dias = listOf("Día 1" to listOf(Ejercicio("e-x", "Otro", PECHO)))))

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaRutina.Error(sinConexion = false), estado.precarga)
    }

    // ---- Cambios sin guardar ----

    @Test
    fun `hay cambios solo si el borrador es distinto de lo cargado`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(version = 3))
        viewModel.iniciar("a1")
        advanceUntilIdle()

        viewModel.agregarDia()
        assertTrue(estado.hayCambios)
        assertTrue(estado.puedeGuardar)
        assertEquals(AyudaDeGuardado.NuevaVersion(4), estado.ayudaDeGuardado)

        viewModel.quitarDia(1)
        assertFalse(estado.hayCambios)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `sin dias no se puede guardar aunque haya cambios`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba())
        viewModel.iniciar("a1")
        advanceUntilIdle()

        viewModel.quitarDia(0)
        viewModel.confirmarQuitarDia()

        assertTrue(estado.hayCambios)
        assertFalse(estado.puedeGuardar)
        assertEquals(AyudaDeGuardado.SinDias, estado.ayudaDeGuardado)
    }

    @Test
    fun `sin rutina previa la ayuda dice que es la primera version`() = runTest(mainDispatcherRule.dispatcher) {
        viewModel.iniciar("a1")
        advanceUntilIdle()

        viewModel.agregarDia()

        assertEquals(AyudaDeGuardado.PrimeraVersion, estado.ayudaDeGuardado)
    }

    // ---- Guardar ----

    /** Precarga una rutina de 2 días con ejercicios y la edita (intercambia los días) para poder guardar. */
    private fun TestScope.conRutinaEditada() {
        rutinas.ponerRutina(
            rutinaDePrueba(version = 3, dias = listOf("Día 1" to listOf(PRESS_BANCA), "Espalda" to listOf(REMO))),
        )
        viewModel.iniciar("a1")
        advanceUntilIdle()
        viewModel.moverDia(0, 1)
    }

    private fun falloAlGuardar(error: ErrorDeRutina) {
        rutinas.alGuardar = { _, _ -> Result.failure(error) }
    }

    @Test
    fun `guardar manda el borrador con los nombres resueltos y avisa la version nueva`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()

        viewModel.rutinaGuardada.test {
            viewModel.guardar()
            assertTrue(estado.guardando)
            advanceUntilIdle()

            assertEquals(4, awaitItem())
        }
        assertEquals(listOf("Espalda", "Día 2"), rutinas.guardados.single().dias.map { it.nombre })
        assertEquals(EstadoDeGuardado.Inactivo, estado.guardado)
        assertEquals(4, estado.versionVigente)
        assertFalse(estado.hayCambios)
    }

    @Test
    fun `un doble toque guarda una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()
        val respuesta = CompletableDeferred<Unit>()
        rutinas.alGuardar = { _, _ ->
            respuesta.await()
            Result.success(rutinaDePrueba(version = 4))
        }

        viewModel.guardar()
        viewModel.guardar()
        advanceUntilIdle()
        respuesta.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, rutinas.guardados.size)
    }

    @Test
    fun `sin cambios guardar no llama al repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba())
        viewModel.iniciar("a1")
        advanceUntilIdle()

        viewModel.guardar()
        advanceUntilIdle()

        assertTrue(rutinas.guardados.isEmpty())
    }

    @Test
    fun `un dia sin ejercicios se frena en local y no va al servidor`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()
        viewModel.agregarDia()

        viewModel.guardar()
        advanceUntilIdle()

        assertTrue(rutinas.guardados.isEmpty())
        assertTrue(estado.validacionVisible)
        assertEquals(listOf(2), estado.diasSinEjercicios)
        assertEquals(EstadoDeGuardado.Inactivo, estado.guardado)
    }

    @Test
    fun `dos dias con el mismo nombre resuelto se frenan en local`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(
            rutinaDePrueba(dias = listOf("día 3" to listOf(PRESS_BANCA), "Pecho" to listOf(REMO), "Día 3" to listOf(APERTURAS))),
        )
        viewModel.iniciar("a1")
        advanceUntilIdle()
        viewModel.abrirDia(1)
        viewModel.onNombreDiaChange("Espalda")

        viewModel.guardar()
        advanceUntilIdle()

        assertTrue(rutinas.guardados.isEmpty())
        assertEquals(listOf(2), estado.diasConNombreInvalido)
    }

    @Test
    fun `sin conexion al guardar conserva el borrador y deja reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()
        val borrador = estado.borrador
        falloAlGuardar(ErrorDeRutina.SinConexion())

        viewModel.guardar()
        advanceUntilIdle()

        assertEquals(EstadoDeGuardado.Fallo(ErrorDeGuardado.SinConexion), estado.guardado)
        assertEquals(borrador, estado.borrador)
        assertTrue(estado.puedeGuardar)

        rutinas.alGuardar = { _, _ -> Result.success(rutinaDePrueba(version = 4)) }
        viewModel.guardar()
        advanceUntilIdle()
        assertEquals(EstadoDeGuardado.Inactivo, estado.guardado)
        assertEquals(2, rutinas.guardados.size)
    }

    @Test
    fun `conflicto, error inesperado y alumno no encontrado se distinguen`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()

        falloAlGuardar(ErrorDeRutina.ConflictoDeConcurrencia())
        viewModel.guardar()
        advanceUntilIdle()
        assertEquals(EstadoDeGuardado.Fallo(ErrorDeGuardado.Conflicto), estado.guardado)

        falloAlGuardar(ErrorDeRutina.Inesperado())
        viewModel.guardar()
        advanceUntilIdle()
        assertEquals(EstadoDeGuardado.Fallo(ErrorDeGuardado.Generico), estado.guardado)

        falloAlGuardar(ErrorDeRutina.AlumnoNoEncontrado())
        viewModel.guardar()
        advanceUntilIdle()
        assertEquals(EstadoDeGuardado.Fallo(ErrorDeGuardado.AlumnoNoDisponible), estado.guardado)
        assertEquals(2, estado.borrador.dias.size)
    }

    @Test
    fun `guardar pasa a error a los 15 segundos`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()
        rutinas.alGuardar = { _, _ -> awaitCancellation() }

        viewModel.guardar()
        advanceTimeBy(14_000)
        assertTrue(estado.guardando)
        advanceTimeBy(1_500)

        assertEquals(EstadoDeGuardado.Fallo(ErrorDeGuardado.Generico), estado.guardado)
        assertTrue(estado.puedeGuardar)
    }

    @Test
    fun `un rechazo del servidor marca el dia, la marca sigue al dia y se borra al editarlo`() =
        runTest(mainDispatcherRule.dispatcher) {
            conRutinaEditada()
            val detalle = DetalleDeValidacion(
                dia = 1,
                ejercicio = 0,
                campo = CampoEjercicio.SERIES,
                mensaje = "Las series tienen que ser entre 1 y 10.",
            )
            falloAlGuardar(ErrorDeRutina.Validacion("Revisá la rutina.", listOf(detalle, detalle.copy(dia = 9))))

            viewModel.guardar()
            advanceUntilIdle()

            assertEquals(setOf(1), estado.diasConProblemaDelServidor)
            assertTrue((estado.guardado as EstadoDeGuardado.Fallo).error is ErrorDeGuardado.Validacion)

            viewModel.moverDia(1, -1)
            assertEquals(setOf(0), estado.diasConProblemaDelServidor)

            viewModel.abrirDia(0)
            viewModel.onNombreDiaChange("Piernas")
            assertTrue(estado.diasConProblemaDelServidor.isEmpty())
        }

    @Test
    fun `al volver a guardar desaparece el aviso anterior`() = runTest(mainDispatcherRule.dispatcher) {
        conRutinaEditada()
        falloAlGuardar(ErrorDeRutina.SinConexion())
        viewModel.guardar()
        advanceUntilIdle()
        val respuesta = CompletableDeferred<Unit>()
        rutinas.alGuardar = { _, _ ->
            respuesta.await()
            Result.success(rutinaDePrueba(version = 4))
        }

        viewModel.guardar()
        runCurrent()

        assertEquals(EstadoDeGuardado.Guardando, estado.guardado)
        respuesta.complete(Unit)
        advanceUntilIdle()
    }
}
