package com.glasser.android.feature.nutricion.ui

import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.DetalleDeValidacionPlan
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.DOMINGO
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.LUNES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.MARTES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.MIERCOLES
import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.feature.nutricion.domain.LecturaDeCantidad
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoach
import com.glasser.android.testutil.FakeAlumnoRepository
import com.glasser.android.testutil.FakePlanAlimentacionCoachRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alumnoActivo
import com.glasser.android.testutil.planConUnDesayuno
import com.glasser.android.testutil.planDePrueba
import com.glasser.android.testutil.yogurDePrueba
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConstructorPlanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val alumnos = FakeAlumnoRepository()
    private val planes = FakePlanAlimentacionCoachRepository()
    private val viewModel = ConstructorPlanViewModel(alumnos, planes)

    private val estado get() = viewModel.uiState.value

    /** Abre el constructor para el alumno "a1" con [plan] como versión vigente (`null` es el `204`). */
    private fun TestScope.abrir(plan: PlanAlimentacionCoach? = null) {
        alumnos.ponerAlumnos(listOf(alumnoActivo(id = "a1", nombre = "Tomás Medina")))
        planes.alVigente = { Result.success(plan) }
        viewModel.iniciar("a1")
        advanceUntilIdle()
    }

    /** Arma Lunes con "Desayuno" y un yogur: un plan que se puede guardar. */
    private fun armarUnDesayuno(nombre: String = "Desayuno") {
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.onNombreChange(nombre)
        viewModel.terminarNombre()
        viewModel.abrirComida(estado.dia!!.comidas.single().clave)
        viewModel.elegirAlimento(yogurDePrueba())
        viewModel.confirmarFormulario()
    }

    // ---- Precarga ----

    @Test
    fun `con un plan vigente precarga el borrador, la version y no hay cambios`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())

        assertEquals(PrecargaPlan.Lista, estado.precarga)
        assertEquals("Tomás Medina", estado.nombreAlumno)
        assertEquals(3, estado.versionVigente)
        assertEquals(listOf(LUNES), estado.borrador.dias.map { it.dia })
        assertFalse(estado.hayCambios)
        assertEquals(AyudaDeGuardadoPlan.Bloqueado(BloqueoDeGuardado.SinCambios), estado.ayudaDeGuardado)
    }

    @Test
    fun `sin plan (204) abre vacio y sin error`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)

        assertEquals(PrecargaPlan.Lista, estado.precarga)
        assertNull(estado.versionVigente)
        assertTrue(estado.borrador.dias.isEmpty())
        assertEquals(AyudaDeGuardadoPlan.Bloqueado(BloqueoDeGuardado.SinDias), estado.ayudaDeGuardado)
    }

    @Test
    fun `sin conexion al abrir no abre en blanco y reintentar vuelve a pedir el plan`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.failure(ErrorDePlanCoach.SinConexion()) }
        viewModel.iniciar("a1")
        advanceUntilIdle()
        assertEquals(PrecargaPlan.Error(sinConexion = true), estado.precarga)
        assertFalse(estado.puedeGuardar)

        planes.alVigente = { Result.success(planConUnDesayuno()) }
        viewModel.reintentarCarga()
        advanceUntilIdle()

        assertEquals(PrecargaPlan.Lista, estado.precarga)
        assertEquals(2, planes.cantidadDeVigentes)
    }

    @Test
    fun `un error cualquiera al abrir no dice que no hay conexion`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.failure(ErrorDePlanCoach.Inesperado()) }
        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaPlan.Error(sinConexion = false), estado.precarga)
    }

    @Test
    fun `un 404 al abrir deja el alumno no disponible`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { Result.failure(ErrorDePlanCoach.AlumnoNoDisponible()) }
        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(PrecargaPlan.AlumnoNoDisponible, estado.precarga)
    }

    @Test
    fun `si el servidor no responde en 10 segundos pasa a error`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alVigente = { awaitCancellation() }
        viewModel.iniciar("a1")
        advanceTimeBy(TIEMPO_MAXIMO_CARGA_DEL_PLAN_MS + 1)

        assertEquals(PrecargaPlan.Error(sinConexion = false), estado.precarga)
    }

    @Test
    fun `iniciar de nuevo con el mismo alumno no pisa lo que se armo`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(MARTES)

        viewModel.iniciar("a1")
        advanceUntilIdle()

        assertEquals(1, planes.cantidadDeVigentes)
        assertEquals(listOf(MARTES), estado.borrador.dias.map { it.dia })
    }

    // ---- Armar y guardar ----

    @Test
    fun `armar un desayuno y guardarlo manda el borrador y avisa la version del servidor`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        assertTrue(estado.puedeGuardar)
        planes.alGuardar = { _, borrador -> Result.success(planDePrueba(version = 4, dias = borrador.dias)) }

        viewModel.planGuardado.test {
            viewModel.guardar()
            advanceUntilIdle()

            assertEquals(4, awaitItem())
        }
        assertEquals(1, planes.guardados.size)
        assertEquals("Desayuno", planes.guardados.single().dias.single().comidas.single().nombreLimpio)
        assertEquals(ResumenDePlanGuardado(version = 4, dias = 1, comidas = 1), estado.resumenGuardado)
        assertEquals(4, estado.versionVigente)
        assertFalse(estado.hayCambios)
        assertEquals(EstadoDeGuardadoPlan.Inactivo, estado.guardado)
    }

    @Test
    fun `agregar un dia lo deja abierto, solo ofrece los libres y no repite`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)

        assertTrue(viewModel.agregarDia(MIERCOLES))

        assertEquals(MIERCOLES, estado.diaActual)
        assertFalse(MIERCOLES in estado.diasLibres)
        assertFalse(viewModel.agregarDia(MIERCOLES))
    }

    @Test
    fun `con 7 dias no se puede agregar otro`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        DiaDeLaSemana.entries.forEach { assertTrue(viewModel.agregarDia(it)) }

        assertFalse(estado.puedeAgregarDia)
        viewModel.abrirSelectorParaAgregarDia()
        assertNull(estado.selectorDeDia)
    }

    @Test
    fun `una comida nueva nace sin nombre, con el nombre en edicion y marcada`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)

        val clave = viewModel.agregarComida()

        assertNotNull(clave)
        assertEquals(clave, estado.comidaEnNombre)
        assertEquals(setOf(MotivoDeComida.SIN_NOMBRE, MotivoDeComida.SIN_ALIMENTOS), estado.motivosDeComida(clave!!).toSet())
        assertTrue(LUNES in estado.diasConProblema)
    }

    @Test
    fun `el nombre se recorta a 60 caracteres`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()

        viewModel.onNombreChange("a".repeat(100))

        assertEquals(60, estado.dia!!.comidas.single().nombre.length)
        assertTrue(estado.nombreTocado)
    }

    // ---- Bloqueos de Guardar ----

    @Test
    fun `sin dias, sin comidas, comida incompleta y sin cambios bloquean Guardar con su causa`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        assertEquals(BloqueoDeGuardado.SinDias, estado.bloqueoDeGuardado)

        viewModel.agregarDia(LUNES)
        assertEquals(BloqueoDeGuardado.SinComidas, estado.bloqueoDeGuardado)

        viewModel.agregarComida()
        assertEquals(BloqueoDeGuardado.ComidaIncompleta, estado.bloqueoDeGuardado)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `con el plan recien cargado Guardar dice que no hay cambios y no llama al servidor`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())

        viewModel.guardar()
        advanceUntilIdle()

        assertEquals(BloqueoDeGuardado.SinCambios, estado.bloqueoDeGuardado)
        assertTrue(planes.guardados.isEmpty())
    }

    @Test
    fun `dos comidas con el mismo nombre en un dia, sin distinguir mayusculas, bloquean Guardar`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno("Desayuno")
        viewModel.abrirDia(LUNES)
        val otra = viewModel.agregarComida()!!
        viewModel.onNombreChange("DESAYUNO")

        assertTrue(MotivoDeComida.NOMBRE_REPETIDO in estado.motivosDeComida(otra))
        assertEquals(BloqueoDeGuardado.ComidaIncompleta, estado.bloqueoDeGuardado)
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `elegir de nuevo un alimento que ya esta en la comida avisa y no abre la hoja`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()

        viewModel.eventos.test {
            assertFalse(viewModel.elegirAlimento(yogurDePrueba()))

            assertEquals(PlanEvento.AlimentoRepetido("Yogur natural"), awaitItem())
        }
        assertNull(estado.formulario)
        assertEquals(1, estado.comida!!.alimentos.size)
    }

    @Test
    fun `la comida no pasa de 20 alimentos`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.abrirComida(estado.dia!!.comidas.single().clave)
        repeat(20) { indice ->
            assertTrue(viewModel.elegirAlimento(yogurDePrueba(id = "a-$indice")))
            assertTrue(viewModel.confirmarFormulario())
        }

        assertFalse(estado.puedeAgregarAlimento)
        assertFalse(viewModel.elegirAlimento(yogurDePrueba(id = "a-extra")))
    }

    @Test
    fun `el dia no pasa de 8 comidas`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        repeat(8) { assertNotNull(viewModel.agregarComida()) }

        assertFalse(estado.puedeAgregarComida)
        assertNull(viewModel.agregarComida())
    }

    // ---- Hoja de parámetros ----

    @Test
    fun `la hoja arranca con la primera porcion y cantidad 1, y calcula cantidad por macros de la porcion`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.abrirComida(estado.dia!!.comidas.single().clave)

        viewModel.elegirAlimento(yogurDePrueba())
        val formulario = estado.formulario!!
        assertEquals("1", formulario.cantidadTexto)
        assertEquals(yogurDePrueba().porciones.first().id, formulario.porcionId)
        assertEquals(Macros(10_000, 1_000, 1_500, 0), formulario.macros)

        viewModel.onCantidadChange("1,5")
        assertEquals(Macros(15_000, 1_500, 2_250, 0), estado.formulario!!.macros)
    }

    @Test
    fun `una cantidad invalida bloquea el boton y no calcula nada`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.abrirComida(estado.dia!!.comidas.single().clave)
        viewModel.elegirAlimento(yogurDePrueba())

        mapOf(
            "" to ErrorDeParametros.CantidadVacia,
            "0" to ErrorDeParametros.CantidadCero,
            "10000" to ErrorDeParametros.CantidadExcedeMaximo,
            "1.5" to ErrorDeParametros.CantidadFormatoInvalido,
            "1,555" to ErrorDeParametros.CantidadFormatoInvalido,
        ).forEach { (texto, esperado) ->
            viewModel.onCantidadChange(texto)

            assertEquals(texto, esperado, estado.formulario!!.error)
            assertNull(texto, estado.formulario!!.macros)
            assertFalse(texto, viewModel.confirmarFormulario())
        }
        assertTrue(estado.comida!!.alimentos.isEmpty())
    }

    @Test
    fun `los botones mas y menos mueven la cantidad de a 0,5`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.abrirComida(estado.dia!!.comidas.single().clave)
        viewModel.elegirAlimento(yogurDePrueba())

        viewModel.onCantidadPaso(1.5)
        assertEquals("1,5", estado.formulario!!.cantidadTexto)
        assertEquals(LecturaDeCantidad.Valida(150), estado.formulario!!.lectura)
    }

    @Test
    fun `editar un alimento cambia su porcion y su cantidad`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        val alimento = estado.comida!!.alimentos.single()
        val otraPorcion = yogurDePrueba().porciones.last()

        viewModel.editarAlimento(alimento.clave)
        assertTrue(estado.formulario!!.esEdicion)
        viewModel.onPorcionElegida(otraPorcion.id)
        viewModel.onCantidadChange("2")
        assertTrue(viewModel.confirmarFormulario())

        val editado = estado.comida!!.alimentos.single()
        assertEquals(otraPorcion.id, editado.porcionId)
        assertEquals(200, editado.cantidadCentesimas)
        assertNull(estado.formulario)
    }

    @Test
    fun `quitar el alimento en edicion ofrece deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        viewModel.editarAlimento(estado.comida!!.alimentos.single().clave)

        viewModel.eventos.test {
            viewModel.quitarAlimentoEnEdicion()
            assertEquals(PlanEvento.AlimentoQuitado, awaitItem())
        }
        assertTrue(estado.comida!!.alimentos.isEmpty())

        viewModel.deshacer()
        assertEquals(1, estado.comida!!.alimentos.size)
    }

    // ---- Comidas ----

    @Test
    fun `mover una comida cambia la posicion y los extremos no se mueven`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        val primera = viewModel.agregarComida()!!
        viewModel.onNombreChange("Desayuno")
        val segunda = viewModel.agregarComida()!!
        viewModel.onNombreChange("Almuerzo")

        assertNull(viewModel.moverComida(primera, -1))
        assertEquals(2, viewModel.moverComida(primera, 1))
        assertEquals(listOf(segunda, primera), estado.dia!!.comidas.map { it.clave })
        assertNull(viewModel.moverComida(primera, 1))
    }

    @Test
    fun `quitar una comida pide confirmacion y se puede deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        val clave = estado.comida!!.clave

        viewModel.quitarComida(clave)
        assertEquals(clave, estado.comidaPorQuitar)
        assertEquals(1, estado.dia!!.comidas.size)

        viewModel.eventos.test {
            viewModel.confirmarQuitarComida()
            assertEquals(PlanEvento.ComidaQuitada("Desayuno"), awaitItem())
        }
        assertTrue(estado.dia!!.comidas.isEmpty())

        viewModel.deshacer()
        assertEquals(1, estado.dia!!.comidas.size)
    }

    // ---- Días ----

    @Test
    fun `quitar un dia sin comidas lo hace al instante y ofrece deshacer`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(MIERCOLES)

        viewModel.eventos.test {
            viewModel.quitarDia(MIERCOLES)
            assertEquals(PlanEvento.DiaQuitado(MIERCOLES), awaitItem())
        }
        assertTrue(estado.borrador.dias.isEmpty())

        viewModel.deshacer()
        assertEquals(listOf(MIERCOLES), estado.borrador.dias.map { it.dia })
    }

    @Test
    fun `quitar un dia con comidas espera la confirmacion y cancelar no cambia nada`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())

        viewModel.quitarDia(LUNES)
        assertEquals(LUNES, estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.cancelarQuitarDia()
        assertNull(estado.diaPorQuitar)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.quitarDia(LUNES)
        viewModel.confirmarQuitarDia()
        assertTrue(estado.borrador.dias.isEmpty())
    }

    @Test
    fun `copiar un dia a otros crea copias con claves nuevas y deshacer lo revierte`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())
        val original = estado.borrador

        viewModel.abrirSelectorParaCopiar(LUNES)
        viewModel.alternarDestinoDeCopia(LUNES)
        viewModel.alternarDestinoDeCopia(MARTES)
        viewModel.alternarDestinoDeCopia(DOMINGO)
        assertEquals(setOf(MARTES, DOMINGO), (estado.selectorDeDia as SelectorDeDia.Copiar).elegidos)

        viewModel.eventos.test {
            viewModel.confirmarCopia()
            assertEquals(PlanEvento.DiaCopiado(LUNES, 2), awaitItem())
        }
        assertEquals(listOf(LUNES, MARTES, DOMINGO), estado.borrador.dias.map { it.dia })
        assertEquals(estado.borrador.dia(LUNES)!!.totales, estado.borrador.dia(MARTES)!!.totales)
        assertNull(estado.selectorDeDia)
        val clavesDeLunes = estado.borrador.dia(LUNES)!!.comidas.map { it.clave }
        assertTrue(estado.borrador.dia(MARTES)!!.comidas.none { it.clave in clavesDeLunes })

        viewModel.deshacer()
        assertEquals(original, estado.borrador)
    }

    @Test
    fun `copiar sin elegir destinos no hace nada`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())
        viewModel.abrirSelectorParaCopiar(LUNES)

        viewModel.confirmarCopia()

        assertEquals(1, estado.borrador.dias.size)
        assertNotNull(estado.selectorDeDia)
    }

    @Test
    fun `copiar sobre un dia ocupado reemplaza sus comidas`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())
        viewModel.agregarDia(MARTES)
        viewModel.agregarComida()
        viewModel.onNombreChange("Cena")

        viewModel.abrirSelectorParaCopiar(LUNES)
        viewModel.alternarDestinoDeCopia(MARTES)
        viewModel.confirmarCopia()

        assertEquals(listOf("Desayuno"), estado.borrador.dia(MARTES)!!.comidas.map { it.nombreLimpio })
    }

    // ---- Fallos al guardar ----

    @Test
    fun `sin conexion al guardar conserva el borrador y Guardar sigue habilitado`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        planes.alGuardar = { _, _ -> Result.failure(ErrorDePlanCoach.SinConexion()) }

        viewModel.guardar()
        advanceUntilIdle()

        assertEquals(EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.SinConexion), estado.guardado)
        assertEquals(1, estado.borrador.dias.size)
        assertTrue(estado.puedeGuardar)
        assertNull(estado.resumenGuardado)
    }

    @Test
    fun `un error del servidor al guardar conserva el borrador`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        planes.alGuardar = { _, _ -> Result.failure(ErrorDePlanCoach.Inesperado()) }

        viewModel.guardar()
        advanceUntilIdle()

        assertEquals(EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.Generico), estado.guardado)
        assertTrue(estado.puedeGuardar)
    }

    @Test
    fun `un 404 al guardar pierde el borrador y deja el alumno no disponible`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        planes.alGuardar = { _, _ -> Result.failure(ErrorDePlanCoach.AlumnoNoDisponible()) }

        viewModel.guardar()
        advanceUntilIdle()

        assertEquals(PrecargaPlan.AlumnoNoDisponible, estado.precarga)
        assertTrue(estado.borrador.dias.isEmpty())
        assertFalse(estado.puedeGuardar)
    }

    @Test
    fun `un 409 deshabilita Guardar con su explicacion y Recargar reemplaza el borrador por la version vigente`() =
        runTest(mainDispatcherRule.dispatcher) {
            abrir(planConUnDesayuno(version = 3))
            viewModel.agregarDia(MARTES)
            planes.alGuardar = { _, _ -> Result.failure(ErrorDePlanCoach.ConflictoDeConcurrencia()) }

            viewModel.guardar()
            advanceUntilIdle()

            assertTrue(estado.conflicto)
            assertFalse(estado.puedeGuardar)
            assertEquals(AyudaDeGuardadoPlan.Bloqueado(BloqueoDeGuardado.Conflicto), estado.ayudaDeGuardado)
            assertEquals(2, estado.borrador.dias.size)

            planes.alVigente = { Result.success(planConUnDesayuno(dia = MIERCOLES, version = 4)) }
            viewModel.recargar()
            advanceUntilIdle()

            assertFalse(estado.conflicto)
            assertEquals(4, estado.versionVigente)
            assertEquals(listOf(MIERCOLES), estado.borrador.dias.map { it.dia })
            assertFalse(estado.hayCambios)
        }

    @Test
    fun `si Recargar falla, el borrador y el conflicto se conservan`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())
        viewModel.agregarDia(MARTES)
        planes.alGuardar = { _, _ -> Result.failure(ErrorDePlanCoach.ConflictoDeConcurrencia()) }
        viewModel.guardar()
        advanceUntilIdle()

        planes.alVigente = { Result.failure(ErrorDePlanCoach.SinConexion()) }
        viewModel.recargar()
        advanceUntilIdle()

        assertTrue(estado.conflicto)
        assertTrue(estado.errorDeRecarga)
        assertFalse(estado.recargando)
        assertEquals(2, estado.borrador.dias.size)
    }

    @Test
    fun `un 400 conserva el borrador y marca el dia y la comida que indica el servidor`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        val comida = estado.comida!!.clave
        planes.alGuardar = { _, _ ->
            Result.failure(
                ErrorDePlanCoach.Validacion(
                    mensaje = "Plan inválido",
                    detalles = listOf(DetalleDeValidacionPlan(LUNES, comida, null, "El nombre ya existe")),
                ),
            )
        }

        viewModel.guardar()
        advanceUntilIdle()

        val fallo = (estado.guardado as EstadoDeGuardadoPlan.Fallo).error as ErrorDeGuardadoPlan.Validacion
        assertEquals("Plan inválido", fallo.mensaje)
        assertEquals(mapOf(LUNES to setOf(comida)), estado.marcasDelServidor)
        assertTrue(LUNES in estado.diasConProblema)
        assertTrue(comida in estado.comidasConProblema)
        assertEquals(1, estado.borrador.dias.size)

        viewModel.abrirDia(LUNES)
        viewModel.agregarComida()
        assertTrue(estado.marcasDelServidor.isEmpty())
    }

    @Test
    fun `un doble toque en Guardar manda una sola vez`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        val respuesta = CompletableDeferred<Result<PlanAlimentacionCoach>>()
        planes.alGuardar = { _, _ -> respuesta.await() }

        viewModel.guardar()
        runCurrent()
        assertTrue(estado.guardando)
        viewModel.guardar()
        runCurrent()

        assertEquals(1, planes.guardados.size)
        respuesta.complete(Result.success(planDePrueba(version = 1, dias = estado.borrador.dias)))
        advanceUntilIdle()
        assertFalse(estado.guardando)
    }

    @Test
    fun `mientras guarda no se puede editar`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        planes.alGuardar = { _, _ ->
            delay(1_000)
            Result.success(planDePrueba(version = 1, dias = estado.borrador.dias))
        }
        viewModel.guardar()
        advanceTimeBy(10)

        assertFalse(viewModel.agregarDia(MARTES))
        assertNull(viewModel.agregarComida())
        assertEquals(1, estado.borrador.dias.size)
    }

    @Test
    fun `si guardar tarda mas de 15 segundos falla sin perder el borrador`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        armarUnDesayuno()
        planes.alGuardar = { _, _ -> awaitCancellation() }

        viewModel.guardar()
        advanceTimeBy(TIEMPO_MAXIMO_GUARDADO_DEL_PLAN_MS + 1)

        assertEquals(EstadoDeGuardadoPlan.Fallo(ErrorDeGuardadoPlan.Generico), estado.guardado)
        assertEquals(1, estado.borrador.dias.size)
    }

    // ---- Confirmar el nombre ----

    @Test
    fun `confirmar el nombre de una comida recien creada abre sus alimentos`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        val clave = viewModel.agregarComida()!!
        viewModel.onNombreChange("Desayuno")

        assertTrue(viewModel.confirmarNombre())

        assertEquals(clave, estado.comidaActual)
        assertNull(estado.comidaEnNombre)
    }

    @Test
    fun `confirmar un nombre vacio no abre los alimentos`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()

        assertFalse(viewModel.confirmarNombre())

        assertNull(estado.comidaActual)
        assertNull(estado.comidaEnNombre)
    }

    @Test
    fun `confirmar el nombre de una comida que ya existia solo termina la edicion`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(planConUnDesayuno())
        viewModel.abrirDia(LUNES)
        val clave = estado.dia!!.comidas.single().clave

        viewModel.editarNombre(clave)
        viewModel.onNombreChange("Desayuno 2")

        assertFalse(viewModel.confirmarNombre())
        assertNull(estado.comidaActual)
        assertNull(estado.comidaEnNombre)
    }

    @Test
    fun `si se pierde el foco antes de confirmar la comida no se abre`() = runTest(mainDispatcherRule.dispatcher) {
        abrir(null)
        viewModel.agregarDia(LUNES)
        viewModel.agregarComida()
        viewModel.onNombreChange("Desayuno")

        viewModel.terminarNombre()

        assertFalse(viewModel.confirmarNombre())
        assertNull(estado.comidaActual)
    }
}
