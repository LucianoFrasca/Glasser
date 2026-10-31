package com.glasser.android.feature.nutricion.ui

import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.ui.MarcaDeEnvio
import com.glasser.android.feature.nutricion.domain.ComidaPlanificada
import com.glasser.android.feature.nutricion.domain.ComparativoDelDia
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDePlanAlimentacion
import com.glasser.android.feature.nutricion.domain.ErrorDeRegistroComida
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.testutil.FakePlanAlimentacionAlumnoRepository
import com.glasser.android.testutil.FakeRegistroComidaRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.comidaPlanificadaDePrueba
import com.glasser.android.testutil.planDelDiaDePrueba
import com.glasser.android.testutil.registroDeComidaDePrueba
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NutricionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val planes = FakePlanAlimentacionAlumnoRepository()
    private val registros = FakeRegistroComidaRepository()

    private val base = Instant.parse("2026-10-29T15:00:00Z")
    private val hoy = base.atZone(ZoneId.systemDefault()).toLocalDate()
    private val diaDeHoy = DiaDeLaSemana.de(hoy)

    private val almuerzo = comidaPlanificadaDePrueba("c-1", "Almuerzo", orden = 0)
    private val merienda = comidaPlanificadaDePrueba("c-2", "Merienda", orden = 1)

    private fun ponerPlan(vararg comidas: ComidaPlanificada) =
        planes.ponerPlan(planDelDiaDePrueba(diaDeHoy, comidas.toList()))

    // El reloj sigue al reloj virtual del test, así el antirrebote de "Sin enviar" se puede avanzar.
    private fun kotlinx.coroutines.test.TestScope.crearViewModel() =
        NutricionViewModel(planes, registros) { base.plusMillis(testScheduler.currentTime) }

    private fun NutricionUiState.conComidas() = plan as EstadoDelPlan.ConComidas

    @Test
    fun `hasta que Room responde no hay nada que pintar y despues la espera de la primera descarga`() =
        runTest(mainDispatcherRule.dispatcher) {
            planes.alSincronizar = { awaitCancellation() }
            val viewModel = crearViewModel()

            assertEquals(EstadoDelPlan.Inicializando, viewModel.uiState.value.plan)
            runCurrent()
            assertEquals(EstadoDelPlan.Cargando, viewModel.uiState.value.plan)
        }

    @Test
    fun `con plan en Room muestra las comidas sin pasar por la espera`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo, merienda)
        planes.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()

        viewModel.uiState.test {
            assertEquals(EstadoDelPlan.Inicializando, awaitItem().plan)
            runCurrent()
            assertTrue(awaitItem().plan is EstadoDelPlan.ConComidas)
        }
    }

    @Test
    fun `la primera comida pendiente es la proxima y las demas no`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo, merienda)
        val viewModel = crearViewModel()
        runCurrent()

        val comidas = viewModel.uiState.value.conComidas().comidas
        assertEquals(listOf("Almuerzo", "Merienda"), comidas.map { it.nombre })
        assertEquals(EstadoDeComida.Pendiente(proxima = true, registrando = false), comidas[0].estado)
        assertEquals(EstadoDeComida.Pendiente(proxima = false, registrando = false), comidas[1].estado)
    }

    @Test
    fun `sin plan despues de bajarlo dice que el coach todavia no asigno uno`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoDelPlan.SinPlan, viewModel.uiState.value.plan)
        assertEquals(1, planes.sincronizacionesSolicitadas)
    }

    @Test
    fun `sin plan y sin conexion pide conectarse una vez`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alSincronizar = { Result.failure(ErrorDePlanAlimentacion.SinConexion()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoDelPlan.NuncaDescargadaSinConexion, viewModel.uiState.value.plan)
    }

    @Test
    fun `sin plan y con un error del servidor ofrece reintentar`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alSincronizar = { Result.failure(ErrorDePlanAlimentacion.Inesperado()) }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoDelPlan.ErrorDeDescarga, viewModel.uiState.value.plan)
    }

    @Test
    fun `si la primera descarga pasa de 10 segundos termina en error y no sigue esperando`() =
        runTest(mainDispatcherRule.dispatcher) {
            planes.alSincronizar = { awaitCancellation() }
            val viewModel = crearViewModel()
            runCurrent()
            advanceTimeBy(9_999)
            assertEquals(EstadoDelPlan.Cargando, viewModel.uiState.value.plan)

            advanceTimeBy(2)
            assertEquals(EstadoDelPlan.ErrorDeDescarga, viewModel.uiState.value.plan)
        }

    @Test
    fun `un plan sin comidas ese dia es un dia sin comidas`() = runTest(mainDispatcherRule.dispatcher) {
        planes.ponerPlan(planDelDiaDePrueba(diaDeHoy, emptyList()))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoDelPlan.DiaSinComidas, viewModel.uiState.value.plan)
    }

    @Test
    fun `una comida registrada pasa a registrada y la siguiente pendiente pasa a ser la proxima`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo, merienda)
            registros.registros.value = listOf(registroDeComidaDePrueba("r-1", almuerzo, hoy))
            val viewModel = crearViewModel()
            runCurrent()

            val comidas = viewModel.uiState.value.conComidas().comidas
            assertTrue(comidas[0].estado is EstadoDeComida.Registrada)
            assertEquals(EstadoDeComida.Pendiente(proxima = true, registrando = false), comidas[1].estado)
        }

    @Test
    fun `todas registradas no deja ninguna pendiente`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo)
        registros.registros.value = listOf(registroDeComidaDePrueba("r-1", almuerzo, hoy))
        val viewModel = crearViewModel()
        runCurrent()

        assertTrue(viewModel.uiState.value.conComidas().todasRegistradas)
        assertNull(viewModel.uiState.value.plan.comidasDeHoy()?.proxima)
    }

    @Test
    fun `la comparativa usa lo asignado del repositorio y, si falta, los totales del dia`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo, merienda)
            val viewModel = crearViewModel()
            runCurrent()
            val totales = viewModel.uiState.value.conComidas().comparativa.asignado
            assertEquals(almuerzo.asignado + merienda.asignado, totales)

            val asignado = Macros(210_000, 15_000, 23_000, 7_000)
            registros.comparativo.value = ComparativoDelDia(asignado, Macros(124_000, 8_200, 14_000, 3_100), 1, 0)
            runCurrent()

            val comparativa = viewModel.uiState.value.conComidas().comparativa
            assertEquals(asignado, comparativa.asignado)
            assertEquals(Macros(124_000, 8_200, 14_000, 3_100), comparativa.consumido)
        }

    @Test
    fun `comi lo asignado registra el plan completo de hoy sin alimentos ni texto y avisa para deshacer`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo, merienda)
            registros.alRegistrar = { Result.success("r-9") }
            val viewModel = crearViewModel()
            runCurrent()

            viewModel.eventos.test {
                viewModel.onComiLoAsignado("c-1")
                runCurrent()

                assertEquals(EventoDeNutricion.ComidaRegistrada("r-9", "Almuerzo"), awaitItem())
            }
            val llamada = registros.llamadas.single()
            assertEquals("c-1", llamada.comidaPlanificadaId)
            assertEquals(hoy, llamada.fecha)
            assertEquals(ModalidadDeComida.PLAN_COMPLETO, llamada.modalidad)
            assertNull(llamada.alimentos)
            assertNull(llamada.descripcion)
        }

    @Test
    fun `un segundo toque mientras se registra no la registra otra vez`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo)
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onComiLoAsignado("c-1")
        viewModel.onComiLoAsignado("c-1")
        runCurrent()

        assertEquals(1, registros.llamadas.size)
    }

    @Test
    fun `mientras se escribe el registro el boton de la comida queda deshabilitado`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo)
            registros.alRegistrar = { awaitCancellation() }
            val viewModel = crearViewModel()
            runCurrent()

            viewModel.onComiLoAsignado("c-1")
            runCurrent()

            val estado = viewModel.uiState.value.conComidas().comidas.single().estado as EstadoDeComida.Pendiente
            assertTrue(estado.registrando)
        }

    @Test
    fun `si no se pudo escribir avisa y el boton vuelve a estar disponible`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo)
        registros.alRegistrar = { Result.failure(ErrorDeRegistroComida.NoSePudoGuardar()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onComiLoAsignado("c-1")
            runCurrent()
            assertEquals(EventoDeNutricion.NoSePudoRegistrar, awaitItem())
        }
        val estado = viewModel.uiState.value.conComidas().comidas.single().estado as EstadoDeComida.Pendiente
        assertFalse(estado.registrando)
    }

    @Test
    fun `no registra una comida que ya esta registrada ni una que no existe`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo)
        registros.registros.value = listOf(registroDeComidaDePrueba("r-1", almuerzo, hoy))
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.onComiLoAsignado("c-1")
        viewModel.onComiLoAsignado("no-existe")
        runCurrent()

        assertTrue(registros.llamadas.isEmpty())
    }

    @Test
    fun `deshacer borra el registro y devuelve la comida a pendiente para volver a registrarla`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo)
            registros.alRegistrar = { Result.success("r-1") }
            val viewModel = crearViewModel()
            runCurrent()
            viewModel.onComiLoAsignado("c-1")
            runCurrent()
            registros.registros.value = listOf(registroDeComidaDePrueba("r-1", almuerzo, hoy))
            runCurrent()

            viewModel.eventos.test {
                assertEquals(EventoDeNutricion.ComidaRegistrada("r-1", "Almuerzo"), awaitItem())
                viewModel.onDeshacer("r-1")
                runCurrent()
                assertEquals(EventoDeNutricion.ComidaDeshecha("Almuerzo"), awaitItem())
            }
            registros.registros.value = emptyList()
            runCurrent()

            assertEquals(listOf("r-1"), registros.deshechos)
            val estado = viewModel.uiState.value.conComidas().comidas.single().estado as EstadoDeComida.Pendiente
            assertFalse(estado.registrando)
        }

    @Test
    fun `si ya no se puede deshacer lo avisa y no cambia nada`() = runTest(mainDispatcherRule.dispatcher) {
        ponerPlan(almuerzo)
        registros.alDeshacer = { Result.failure(ErrorDeRegistroComida.NoSePuedeDeshacer()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onDeshacer("r-1")
            runCurrent()
            assertEquals(EventoDeNutricion.NoSePuedeDeshacer, awaitItem())
        }
    }

    @Test
    fun `lo guardado desde Registrar comida se ofrece deshacer en Nutricion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onComidaGuardada("r-3", "Cena")
            assertEquals(EventoDeNutricion.ComidaRegistrada("r-3", "Cena"), awaitItem())
        }
    }

    @Test
    fun `una comida pendiente de envio muestra Sin enviar 5 segundos despues de salir de la ventana de deshacer`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo)
            registros.registros.value = listOf(
                registroDeComidaDePrueba("r-1", almuerzo, hoy, envio = EstadoDeEnvioDeRegistro.PENDIENTE, creadoEn = base),
            )
            val viewModel = crearViewModel()
            runCurrent()
            fun marca() = (viewModel.uiState.value.conComidas().comidas.single().estado as EstadoDeComida.Registrada).marca

            // 10 s de ventana + 1 s de margen + 5 s de antirrebote.
            assertEquals(MarcaDeEnvio.NINGUNA, marca())
            advanceTimeBy(15_999)
            runCurrent()
            assertEquals(MarcaDeEnvio.NINGUNA, marca())
            advanceTimeBy(2)
            runCurrent()
            assertEquals(MarcaDeEnvio.SIN_ENVIAR, marca())
        }

    @Test
    fun `una comida enviada no dice nada y una rechazada dice que no se pudo enviar`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo, merienda)
            registros.registros.value = listOf(
                registroDeComidaDePrueba("r-1", almuerzo, hoy, envio = EstadoDeEnvioDeRegistro.ENVIADO),
                registroDeComidaDePrueba("r-2", merienda, hoy, envio = EstadoDeEnvioDeRegistro.RECHAZADO),
            )
            registros.rechazadas.value = 1
            val viewModel = crearViewModel()
            runCurrent()

            val comidas = viewModel.uiState.value.conComidas().comidas
            assertEquals(MarcaDeEnvio.NINGUNA, (comidas[0].estado as EstadoDeComida.Registrada).marca)
            assertEquals(MarcaDeEnvio.NO_SE_PUDO_ENVIAR, (comidas[1].estado as EstadoDeComida.Registrada).marca)
            assertEquals(1, viewModel.uiState.value.comidasRechazadas)
        }

    @Test
    fun `reintentar sin conexion avisa al instante y con conexion baja el plan`() = runTest(mainDispatcherRule.dispatcher) {
        planes.alSincronizar = { Result.failure(ErrorDePlanAlimentacion.SinConexion()) }
        val viewModel = crearViewModel()
        runCurrent()

        viewModel.eventos.test {
            viewModel.onReintentar()
            runCurrent()
            assertEquals(EventoDeNutricion.SinConexionAlRevisar, awaitItem())

            planes.alSincronizar = {
                ponerPlan(almuerzo)
                Result.success(Unit)
            }
            viewModel.onReintentar()
            runCurrent()
            expectNoEvents()
        }
        assertTrue(viewModel.uiState.value.plan is EstadoDelPlan.ConComidas)
        assertFalse(viewModel.uiState.value.revisando)
    }

    @Test
    fun `una comida libre registrada cuenta como registrada y no tiene macros consumidos`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo)
            registros.registros.value = listOf(
                registroDeComidaDePrueba("r-1", almuerzo, hoy, modalidad = ModalidadDeComida.LIBRE),
            )
            registros.comparativo.value = ComparativoDelDia(null, Macros.CERO, comidasRegistradas = 1, comidasLibres = 1)
            val viewModel = crearViewModel()
            runCurrent()

            val dia = viewModel.uiState.value.conComidas()
            assertNull((dia.comidas.single().estado as EstadoDeComida.Registrada).registro.consumido)
            assertTrue(dia.comparativa.soloLibres)
            assertNull(viewModel.uiState.value.plan.comidasDeHoy()?.kcalDeDiferencia)
        }

    @Test
    fun `un registro de otra version del plan se empareja con la comida del mismo nombre`() =
        runTest(mainDispatcherRule.dispatcher) {
            ponerPlan(almuerzo, merienda)
            val deLaVersionAnterior = comidaPlanificadaDePrueba("viejo-1", "Almuerzo")
            registros.registros.value = listOf(
                registroDeComidaDePrueba("r-1", deLaVersionAnterior, hoy, versionId = "v-0"),
            )
            val viewModel = crearViewModel()
            runCurrent()

            val comidas = viewModel.uiState.value.conComidas().comidas
            assertEquals(2, comidas.size)
            assertEquals("c-1", comidas[0].id)
            assertTrue(comidas[0].estado is EstadoDeComida.Registrada)
            assertEquals(EstadoDeComida.Pendiente(proxima = true, registrando = false), comidas[1].estado)
        }
}
