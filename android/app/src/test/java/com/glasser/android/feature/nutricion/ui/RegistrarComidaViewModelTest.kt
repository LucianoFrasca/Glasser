package com.glasser.android.feature.nutricion.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeRegistroComida
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.NuevoAlimentoConsumido
import com.glasser.android.navigation.ARGUMENTO_COMIDA_PLANIFICADA_ID
import com.glasser.android.testutil.FakePlanAlimentacionAlumnoRepository
import com.glasser.android.testutil.FakeRegistroComidaRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.alimentoDePrueba
import com.glasser.android.testutil.alimentoPlanificadoDePrueba
import com.glasser.android.testutil.comidaPlanificadaDePrueba
import com.glasser.android.testutil.planDelDiaDePrueba
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RegistrarComidaViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val planes = FakePlanAlimentacionAlumnoRepository()
    private val registros = FakeRegistroComidaRepository()

    private val base = Instant.parse("2026-10-29T15:00:00Z")
    private val hoy = base.atZone(ZoneId.systemDefault()).toLocalDate()

    // Pollo: 150 g (1,5 porciones de 100 g). Arroz: 120 g.
    private val pollo = alimentoPlanificadoDePrueba("pollo", "Pechuga de pollo", cantidadCentesimas = 150)
    private val arroz = alimentoPlanificadoDePrueba("arroz", "Arroz integral", cantidadCentesimas = 120)
    private val almuerzo = comidaPlanificadaDePrueba("c-1", "Almuerzo", alimentos = listOf(pollo, arroz))

    private fun TestScope.crearViewModel(comidaId: String = "c-1"): RegistrarComidaViewModel {
        planes.ponerPlan(planDelDiaDePrueba(DiaDeLaSemana.de(hoy), listOf(almuerzo)))
        val viewModel = RegistrarComidaViewModel(
            SavedStateHandle(mapOf(ARGUMENTO_COMIDA_PLANIFICADA_ID to comidaId)),
            planes,
            registros,
        ) { base }
        runCurrent()
        return viewModel
    }

    private fun RegistrarComidaViewModel.contenido() = uiState.value as RegistrarComidaUiState.Contenido

    @Test
    fun `carga la comida con sus alimentos en las cantidades asignadas y se puede guardar de entrada`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            val contenido = viewModel.contenido()
            assertEquals("Almuerzo", contenido.comidaNombre)
            assertEquals(listOf("150", "120"), contenido.alimentos.map { it.cantidadTexto })
            assertEquals(almuerzo.asignado, contenido.total)
            assertTrue(contenido.puedeGuardar)
            assertFalse(contenido.hayCambios)
            assertFalse(contenido.cambiosEnAlimentos)
        }

    @Test
    fun `una comida que no esta en el plan de hoy no esta disponible`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel(comidaId = "otra")

        assertEquals(RegistrarComidaUiState.NoDisponible, viewModel.uiState.value)
    }

    @Test
    fun `guardar sin cambios registra el plan completo sin alimentos ni texto`() = runTest(mainDispatcherRule.dispatcher) {
        registros.alRegistrar = { Result.success("r-1") }
        val viewModel = crearViewModel()

        viewModel.guardada.test {
            viewModel.onGuardar()
            runCurrent()
            assertEquals(ComidaGuardada("r-1", "Almuerzo"), awaitItem())
        }
        val llamada = registros.llamadas.single()
        assertEquals(ModalidadDeComida.PLAN_COMPLETO, llamada.modalidad)
        assertNull(llamada.alimentos)
        assertNull(llamada.descripcion)
        assertEquals(hoy, llamada.fecha)
    }

    @Test
    fun `cambiar una cantidad la deduce como editado y guarda todos los alimentos con la cantidad en porciones`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            viewModel.onCantidadChange("pollo", "180")
            val contenido = viewModel.contenido()
            assertTrue(contenido.cambiosEnAlimentos)
            assertTrue(contenido.hayCambios)
            // 180 g de una porción de 100 g: cantidad × macros de la porción (regla 5).
            assertEquals(180L, contenido.alimentos.first().cantidadCentesimas)
            assertEquals(
                almuerzo.asignado.kcalCentesimas - pollo.macros.kcalCentesimas + 29_700,
                contenido.total?.kcalCentesimas,
            )

            viewModel.onGuardar()
            runCurrent()

            val llamada = registros.llamadas.single()
            assertEquals(ModalidadDeComida.EDITADO, llamada.modalidad)
            assertEquals(
                listOf(
                    NuevoAlimentoConsumido("alimento-pollo", "porcion-pollo", 180),
                    NuevoAlimentoConsumido("alimento-arroz", "porcion-arroz", 120),
                ),
                llamada.alimentos,
            )
            assertNull(llamada.descripcion)
        }

    @Test
    fun `el stepper de gramos suma de a 10 g y se muestra como si lo hubiera tipeado el alumno`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            viewModel.onCantidadPaso("pollo", 160.0)

            assertEquals("160", viewModel.contenido().alimentos.first().cantidadTexto)
            assertEquals(160L, viewModel.contenido().alimentos.first().cantidadCentesimas)
        }

    @Test
    fun `volver a la cantidad asignada deja de ser un cambio`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onCantidadChange("pollo", "180")
        viewModel.onCantidadChange("pollo", "150")

        assertFalse(viewModel.contenido().cambiosEnAlimentos)
        viewModel.onGuardar()
        runCurrent()
        assertEquals(ModalidadDeComida.PLAN_COMPLETO, registros.llamadas.single().modalidad)
    }

    @Test
    fun `una cantidad vacia, cero o no numerica marca el error y no se puede guardar`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            listOf("", "0", "abc", "1,234").forEach { texto ->
                viewModel.onCantidadChange("pollo", texto)
                val contenido = viewModel.contenido()
                assertTrue("'$texto' tiene que ser inválida", contenido.alimentos.first().cantidadConError)
                assertTrue(contenido.hayCantidadInvalida)
                assertFalse(contenido.puedeGuardar)
                assertNull(contenido.total)
            }
            viewModel.onGuardar()
            runCurrent()
            assertTrue(registros.llamadas.isEmpty())
        }

    @Test
    fun `acepta coma o punto y hasta dos decimales`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onCantidadChange("pollo", "152,5")

        assertEquals(153L, viewModel.contenido().alimentos.first().cantidadCentesimas)
        viewModel.onCantidadChange("pollo", "152.5")
        assertEquals(153L, viewModel.contenido().alimentos.first().cantidadCentesimas)
    }

    @Test
    fun `una cantidad por encima del maximo no es valida`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        // 9.999,99 porciones de 100 g son 999.999 g.
        viewModel.onCantidadChange("pollo", "1000000")

        assertTrue(viewModel.contenido().alimentos.first().cantidadConError)
    }

    @Test
    fun `quitar un alimento lo saca y se deduce editado, y el aviso permite volver a ponerlo en su lugar`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            viewModel.onQuitar("pollo")
            assertEquals(listOf("arroz"), viewModel.contenido().alimentos.map { it.clave })
            assertEquals("Pechuga de pollo", viewModel.contenido().quitado?.alimento?.base?.nombre)
            assertTrue(viewModel.contenido().cambiosEnAlimentos)

            viewModel.onDeshacerQuitar()
            assertEquals(listOf("pollo", "arroz"), viewModel.contenido().alimentos.map { it.clave })
            assertNull(viewModel.contenido().quitado)
            assertFalse(viewModel.contenido().cambiosEnAlimentos)
        }

    @Test
    fun `guardar sin un alimento registra un editado con el resto`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onQuitar("arroz")
        viewModel.onGuardar()
        runCurrent()

        val llamada = registros.llamadas.single()
        assertEquals(ModalidadDeComida.EDITADO, llamada.modalidad)
        assertEquals(listOf(NuevoAlimentoConsumido("alimento-pollo", "porcion-pollo", 150)), llamada.alimentos)
    }

    @Test
    fun `sin alimentos no se puede guardar y se explica como seguir`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onQuitar("pollo")
        viewModel.onQuitar("arroz")

        val contenido = viewModel.contenido()
        assertTrue(contenido.sinAlimentos)
        assertFalse(contenido.puedeGuardar)
        viewModel.onGuardar()
        runCurrent()
        assertTrue(registros.llamadas.isEmpty())
    }

    @Test
    fun `el aviso de un alimento quitado que se cierra solo ya no se ofrece, salvo que haya otro mas nuevo`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            viewModel.onQuitar("pollo")
            viewModel.onQuitar("arroz")
            viewModel.onQuitadoDescartado("pollo")
            assertEquals("arroz", viewModel.contenido().quitado?.alimento?.clave)

            viewModel.onQuitadoDescartado("arroz")
            assertNull(viewModel.contenido().quitado)
        }

    @Test
    fun `volver a lo asignado restaura alimentos y cantidades`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onCantidadChange("pollo", "300")
        viewModel.onQuitar("arroz")

        viewModel.onVolverALoAsignado()

        val contenido = viewModel.contenido()
        assertEquals(listOf("150", "120"), contenido.alimentos.map { it.cantidadTexto })
        assertFalse(contenido.cambiosEnAlimentos)
        assertNull(contenido.quitado)
    }

    @Test
    fun `una comida libre guarda el texto sin espacios en las puntas y no manda alimentos`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()

            viewModel.onModoChange(libre = true)
            assertTrue(viewModel.contenido().libreVacia)
            assertFalse(viewModel.contenido().puedeGuardar)

            viewModel.onTextoLibreChange("  Dos empanadas y una gaseosa  ")
            assertTrue(viewModel.contenido().puedeGuardar)
            viewModel.onGuardar()
            runCurrent()

            val llamada = registros.llamadas.single()
            assertEquals(ModalidadDeComida.LIBRE, llamada.modalidad)
            assertEquals("Dos empanadas y una gaseosa", llamada.descripcion)
            assertNull(llamada.alimentos)
        }

    @Test
    fun `una comida libre con solo espacios no se puede guardar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onModoChange(libre = true)
        viewModel.onTextoLibreChange("    ")

        assertFalse(viewModel.contenido().puedeGuardar)
    }

    @Test
    fun `el texto libre se corta en 200 caracteres`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onModoChange(libre = true)
        viewModel.onTextoLibreChange("a".repeat(250))

        assertEquals(200, viewModel.contenido().textoLibre.length)
    }

    @Test
    fun `cambiar de chip no pierde lo escrito ni las cantidades`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onCantidadChange("pollo", "200")
        viewModel.onModoChange(libre = true)
        viewModel.onTextoLibreChange("Pizza")

        viewModel.onModoChange(libre = false)

        assertEquals("200", viewModel.contenido().alimentos.first().cantidadTexto)
        viewModel.onModoChange(libre = true)
        assertEquals("Pizza", viewModel.contenido().textoLibre)
    }

    @Test
    fun `en modo libre una cantidad invalida de los alimentos no impide guardar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onCantidadChange("pollo", "")
        viewModel.onModoChange(libre = true)
        viewModel.onTextoLibreChange("Pizza")

        assertTrue(viewModel.contenido().puedeGuardar)
    }

    @Test
    fun `salir con cambios pide confirmacion y seguir editando la cierra`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        assertFalse(viewModel.contenido().hayCambios)

        viewModel.onCantidadChange("pollo", "200")
        assertTrue(viewModel.contenido().hayCambios)
        viewModel.onPedirSalida()
        assertTrue(viewModel.contenido().confirmandoSalida)

        viewModel.onSeguirEditando()
        assertFalse(viewModel.contenido().confirmandoSalida)
        assertEquals("200", viewModel.contenido().alimentos.first().cantidadTexto)
    }

    @Test
    fun `un texto libre escrito tambien cuenta como cambio sin guardar`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onModoChange(libre = true)
        viewModel.onTextoLibreChange("Pizza")

        assertTrue(viewModel.contenido().hayCambios)
    }

    @Test
    fun `si falla al escribir avisa, conserva los cambios y se puede volver a guardar`() =
        runTest(mainDispatcherRule.dispatcher) {
            registros.alRegistrar = { Result.failure(ErrorDeRegistroComida.NoSePudoGuardar()) }
            val viewModel = crearViewModel()
            viewModel.onCantidadChange("pollo", "200")

            viewModel.onGuardar()
            runCurrent()

            val contenido = viewModel.contenido()
            assertTrue(contenido.errorAlGuardar)
            assertFalse(contenido.guardando)
            assertTrue(contenido.puedeGuardar)
            assertEquals("200", contenido.alimentos.first().cantidadTexto)

            registros.alRegistrar = { Result.success("r-2") }
            viewModel.onGuardar()
            runCurrent()
            assertEquals(2, registros.llamadas.size)
        }

    @Test
    fun `un segundo toque mientras guarda no registra dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        registros.alRegistrar = { awaitCancellation() }
        val viewModel = crearViewModel()

        viewModel.onGuardar()
        viewModel.onGuardar()
        runCurrent()

        assertEquals(1, registros.llamadas.size)
        assertTrue(viewModel.contenido().guardando)
    }

    @Test
    fun `un alimento sin los macros de su porcion no se edita pero se puede registrar como esta`() =
        runTest(mainDispatcherRule.dispatcher) {
            val sinPorcion = alimentoPlanificadoDePrueba("sin", "Postre del coach", macrosPorcion = null)
            val comida = comidaPlanificadaDePrueba("c-1", alimentos = listOf(sinPorcion))
            planes.ponerPlan(planDelDiaDePrueba(DiaDeLaSemana.de(hoy), listOf(comida)))
            val viewModel = RegistrarComidaViewModel(
                SavedStateHandle(mapOf(ARGUMENTO_COMIDA_PLANIFICADA_ID to "c-1")),
                planes,
                registros,
            ) { base }
            runCurrent()

            viewModel.onCantidadChange("sin", "999")

            assertEquals("150", viewModel.contenido().alimentos.single().cantidadTexto)
            assertTrue(viewModel.contenido().puedeGuardar)
        }

    @Test
    fun `cambiar un alimento lo reemplaza en su lugar, hereda la cantidad y se guarda como reemplazado`() =
        runTest(mainDispatcherRule.dispatcher) {
            registros.alRegistrar = { Result.success("r-1") }
            val viewModel = crearViewModel()
            val milanesa = alimentoDePrueba("milanesa", "Milanesa")

            viewModel.onAlimentoElegido(milanesa, reemplazaClave = "pollo", origen = OrigenDelAlimento.ENCONTRADO)

            val contenido = viewModel.contenido()
            assertEquals(listOf("Milanesa", "Arroz integral"), contenido.alimentos.map { it.base.nombre })
            assertEquals("150", contenido.alimentos.first().cantidadTexto)
            assertEquals(AvisoDeAlimento.Cambiado("Pechuga de pollo", "Milanesa"), contenido.aviso)
            assertTrue(contenido.cambiosEnAlimentos)

            viewModel.onGuardar()
            runCurrent()
            val llamada = registros.llamadas.single()
            assertEquals(ModalidadDeComida.REEMPLAZADO, llamada.modalidad)
            assertEquals(
                listOf(
                    NuevoAlimentoConsumido("milanesa", "porcion-milanesa", 150),
                    NuevoAlimentoConsumido("alimento-arroz", "porcion-arroz", 120),
                ),
                llamada.alimentos,
            )
        }

    @Test
    fun `agregar un alimento lo suma al final con 100 g`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onAlimentoElegido(alimentoDePrueba("banana", "Banana"), reemplazaClave = null, origen = OrigenDelAlimento.CARGADO_A_MANO)

        val contenido = viewModel.contenido()
        assertEquals("100", contenido.alimentos.last().cantidadTexto)
        assertEquals(AvisoDeAlimento.GuardadoYAgregado("Banana"), contenido.aviso)
        assertEquals(3, contenido.alimentos.size)
        viewModel.onAvisoMostrado()
        assertNull(viewModel.contenido().aviso)
    }

    @Test
    fun `un alimento que ya esta en la comida no se repite`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()

        viewModel.onAlimentoElegido(alimentoDePrueba("alimento-arroz", "Arroz integral"), null, OrigenDelAlimento.ENCONTRADO)

        assertEquals(2, viewModel.contenido().alimentos.size)
        assertEquals(AvisoDeAlimento.YaEstaba("Arroz integral"), viewModel.contenido().aviso)
    }

    @Test
    fun `volver a lo asignado deshace un reemplazo`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        viewModel.onAlimentoElegido(alimentoDePrueba("milanesa", "Milanesa"), "pollo", OrigenDelAlimento.ENCONTRADO)

        viewModel.onVolverALoAsignado()

        assertFalse(viewModel.contenido().cambiosEnAlimentos)
    }
}
