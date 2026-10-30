package com.glasser.android.feature.nutricion.data

import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDePlanAlimentacion
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.testutil.FakeAlimentoApi
import com.glasser.android.testutil.FakeAlimentoDao
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakePlanAlimentacionAlumnoApi
import com.glasser.android.testutil.FakePlanAlimentacionDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.respuestaVacia
import android.database.sqlite.SQLiteConstraintException
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/** Descarga del plan (reemplazo entero, 204 vacío) y alimentos con lo local primero (D-102, D-104). */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanYAlimentosRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val transaccion = TransaccionRegistrada()

    // ---- Plan ----

    private val planDao = FakePlanAlimentacionDao()
    private val planApi = FakePlanAlimentacionAlumnoApi { Response.success(plan("v-1")) }
    private val planes = PlanAlimentacionAlumnoRepositoryImpl(planApi, planDao, transaccion, sesion, dispatcher)

    private fun plan(versionId: String, prefijo: String = versionId) = PlanAlimentacionDto(
        versionId = versionId,
        version = 1,
        fechaInicio = "2026-10-20T12:00:00Z",
        dias = listOf(
            DiaPlanDto(
                id = "$prefijo-lunes",
                diaSemana = "LUNES",
                totales = MacrosDto(10_000, 0, 0, 0),
                comidas = listOf(
                    ComidaPlanificadaDto(
                        id = "$prefijo-desayuno",
                        nombre = "Desayuno",
                        alimentos = listOf(
                            AlimentoPlanificadoDto("$prefijo-ap", "a-pan", "Pan", null, "p-pan", "1 rebanada", 3_000, 200, MacrosDto(10_000, 0, 0, 0)),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Test
    fun cadaDescargaReemplazaLaCopiaEnteraEnUnaTransaccion() = runTest(dispatcher) {
        planes.observarDia(DiaDeLaSemana.LUNES).test {
            assertNull(awaitItem())
            // El fake emite cada paso del reemplazo; Room, una vez al terminar la transacción: vale el último.
            assertTrue(planes.sincronizar().isSuccess)
            assertEquals("v-1", expectMostRecentItem()!!.versionId)

            planApi.respuesta = { Response.success(plan("v-2")) }
            assertTrue(planes.sincronizar().isSuccess)
            val nuevo = expectMostRecentItem()!!
            assertEquals("v-2", nuevo.versionId)
            assertEquals(listOf("v-2-desayuno"), nuevo.dia!!.comidas.map { it.id })
        }
        assertEquals(listOf("v-2-ap"), planDao.alimentos().map { it.id })
        assertEquals(2, transaccion.cantidad)
    }

    @Test
    fun sinPlanLaCopiaQuedaVaciaYNoEsUnError() = runTest(dispatcher) {
        planes.sincronizar()
        planApi.respuesta = { respuestaVacia(204) }

        assertTrue(planes.sincronizar().isSuccess)

        assertNull(planes.observarDia(DiaDeLaSemana.LUNES).first())
        assertEquals(emptyList<Any>(), planDao.dias())
    }

    @Test
    fun sinConexionOConErrorLaCopiaQuedaComoEstaba() = runTest(dispatcher) {
        planes.sincronizar()
        planApi.respuesta = { throw IOException("sin red") }
        assertTrue(planes.sincronizar().exceptionOrNull() is ErrorDePlanAlimentacion.SinConexion)
        planApi.respuesta = { respuestaVacia(500) }
        assertTrue(planes.sincronizar().exceptionOrNull() is ErrorDePlanAlimentacion.Inesperado)

        assertEquals("v-1", planes.observarDia(DiaDeLaSemana.LUNES).first()!!.versionId)
    }

    @Test
    fun unPlanQueRompeUnaRestriccionDeLaBaseNoCierraLaAppYDejaLaCopiaAnterior() = runTest(dispatcher) {
        planes.sincronizar()
        planApi.respuesta = { throw SQLiteConstraintException("ids repetidos") }

        assertTrue(planes.sincronizar().exceptionOrNull() is ErrorDePlanAlimentacion.Inesperado)
        assertEquals("v-1", planes.observarDia(DiaDeLaSemana.LUNES).first()!!.versionId)
    }

    @Test
    fun unaCuentaDadaDeBajaBorraLaCopia() = runTest(dispatcher) {
        planes.sincronizar()
        planApi.respuesta = { respuestaVacia(404) }

        assertTrue(planes.sincronizar().exceptionOrNull() is ErrorDePlanAlimentacion.CuentaNoDisponible)
        assertNull(planes.observarDia(DiaDeLaSemana.LUNES).first())
    }

    @Test
    fun elPlanSeGuardaConElAlumnoDeLaSesionYOtroNoLoVe() = runTest(dispatcher) {
        planes.sincronizar()

        assertEquals(setOf(ID_ALUMNO), planDao.dias().map { it.alumnoId }.toSet())
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        assertNull(planes.observarDia(DiaDeLaSemana.LUNES).first())
    }

    @Test
    fun siLaSesionCambiaConLaRespuestaEnVueloNoSeEscribeNada() = runTest(dispatcher) {
        planApi.respuesta = {
            sesion.establecer(alumnoId = null)
            Response.success(plan("v-1"))
        }

        assertTrue(planes.sincronizar().isFailure)
        assertEquals(emptyList<Any>(), planDao.planes())
    }

    // ---- Alimentos ----

    private val alimentoDao = FakeAlimentoDao()
    private val alimentoApi = FakeAlimentoApi()
    private val conectividad = FakeConectividad(conectado = true)
    private val alimentos = AlimentoRepositoryImpl(alimentoApi, alimentoDao, transaccion, sesion, conectividad, dispatcher)

    private fun alimento(id: String, nombre: String, codigo: String? = null, fuente: String = "CURADURIA") = AlimentoDto(
        id = id,
        nombre = nombre,
        marca = null,
        codigoBarras = codigo,
        fuente = fuente,
        porciones = listOf(PorcionDto("p-$id", "100 g", 10_000, 25_000, 1_050, 3_000, 800, base = true)),
    )

    @Test
    fun laBusquedaEnLineaGuardaLosResultadosYLaLocalLosMuestra() = runTest(dispatcher) {
        alimentoApi.alBuscar = { _, pagina -> AlimentosPaginaDto(listOf(alimento("a-1", "Leche Entera")), pagina, 50, 51, 2) }

        alimentos.buscar("léche").test {
            assertEquals(emptyList<Any>(), awaitItem())
            assertEquals(PaginaEnLinea(pagina = 0, hayMas = true), alimentos.buscarEnLinea(" leche ", 0).getOrThrow())
            val encontrado = expectMostRecentItem().single()
            assertEquals("Leche Entera", encontrado.nombre)
            assertEquals(25_000L, encontrado.porciones.single().macros.kcalCentesimas)
        }
        assertEquals(listOf("leche" to 0), alimentoApi.busquedas.toList())
        assertEquals(setOf(ID_ALUMNO), alimentoDao.alimentos().map { it.alumnoId }.toSet())
    }

    @Test
    fun sinConexionLaBusquedaEnLineaFallaAlInstanteYLaLocalSigue() = runTest(dispatcher) {
        alimentoDao.guardarAlimentos(listOf(AlimentoEntity(ID_ALUMNO, "a-1", "Leche", null, "leche", null, "CURADURIA")))
        conectividad.conectado = false

        assertTrue(alimentos.buscarEnLinea("leche", 0).exceptionOrNull() is ErrorDeAlimento.SinConexion)

        assertEquals(emptyList<Any>(), alimentoApi.busquedas.toList())
        assertEquals(listOf("a-1"), alimentos.buscar("lech").first().map { it.id })
    }

    @Test
    fun unaFallaDeRedNoRompeLaBusquedaLocal() = runTest(dispatcher) {
        alimentoDao.guardarAlimentos(listOf(AlimentoEntity(ID_ALUMNO, "a-1", "Leche", null, "leche", null, "CURADURIA")))
        alimentoApi.alBuscar = { _, _ -> throw IOException("se cortó") }

        assertTrue(alimentos.buscarEnLinea("leche", 0).exceptionOrNull() is ErrorDeAlimento.SinConexion)
        alimentoApi.alBuscar = { _, _ -> throw retrofit2.HttpException(respuestaVacia<Any>(503)) }
        assertTrue(alimentos.buscarEnLinea("leche", 0).exceptionOrNull() is ErrorDeAlimento.Inesperado)

        assertEquals(listOf("a-1"), alimentos.buscar("leche").first().map { it.id })
    }

    @Test
    fun porCodigoUsaLoLocalSinRedYSiNoLoTraeYLoGuarda() = runTest(dispatcher) {
        alimentoApi.alPedirCodigo = { Response.success(alimento("a-off", "Galletitas", codigo = "7790742001234", fuente = "OPEN_FOOD_FACTS")) }

        val traido = alimentos.porCodigoDeBarras("7790742001234").getOrThrow()
        conectividad.conectado = false
        val local = alimentos.porCodigoDeBarras("7790742001234").getOrThrow()

        assertEquals("a-off", traido.id)
        assertEquals(traido, local)
        assertEquals(FuenteDeAlimento.GLOBAL, local.fuente)
        assertEquals(listOf("7790742001234"), alimentoApi.codigos.toList())
    }

    @Test
    fun laBusquedaEnLineaRechazaUnTextoLargoOUnaPaginaFueraDeRangoSinConsultar() = runTest(dispatcher) {
        assertTrue(alimentos.buscarEnLinea("x".repeat(101), 0).exceptionOrNull() is ErrorDeAlimento.BusquedaInvalida)
        assertTrue(alimentos.buscarEnLinea("leche", -1).exceptionOrNull() is ErrorDeAlimento.BusquedaInvalida)
        assertTrue(alimentos.buscarEnLinea("leche", 1001).exceptionOrNull() is ErrorDeAlimento.BusquedaInvalida)
    }

    @Test
    fun unAlimentoConOtroCodigoQueElPedidoNoSeGuarda() = runTest(dispatcher) {
        alimentoApi.alPedirCodigo = { Response.success(alimento("a-otro", "Otro", codigo = "99999999", fuente = "GLOBAL")) }

        assertTrue(alimentos.porCodigoDeBarras("12345678").exceptionOrNull() is ErrorDeAlimento.Inesperado)
        conectividad.conectado = false
        assertTrue(alimentos.porCodigoDeBarras("99999999").exceptionOrNull() is ErrorDeAlimento.SinConexion)
    }

    @Test
    fun porCodigoDistingueDesconocidoSinConexionYCodigoInvalido() = runTest(dispatcher) {
        alimentoApi.alPedirCodigo = { respuestaVacia(404) }
        assertTrue(alimentos.porCodigoDeBarras("12345678").exceptionOrNull() is ErrorDeAlimento.NoEncontrado)

        alimentoApi.alPedirCodigo = { respuestaVacia(502) }
        assertTrue(alimentos.porCodigoDeBarras("12345678").exceptionOrNull() is ErrorDeAlimento.Inesperado)

        assertTrue(alimentos.porCodigoDeBarras("1234567").exceptionOrNull() is ErrorDeAlimento.CodigoInvalido)
        assertTrue(alimentos.porCodigoDeBarras("12345678a").exceptionOrNull() is ErrorDeAlimento.CodigoInvalido)

        conectividad.conectado = false
        assertTrue(alimentos.porCodigoDeBarras("87654321").exceptionOrNull() is ErrorDeAlimento.SinConexion)
        assertEquals(listOf("12345678", "12345678"), alimentoApi.codigos.toList())
    }

    @Test
    fun losAlimentosGuardadosDeOtraCuentaNoAparecen() = runTest(dispatcher) {
        alimentoDao.guardarAlimentos(
            listOf(AlimentoEntity(ID_OTRO_ALUMNO, "a-manual", "Torta de la abuela", null, "torta de la abuela", "12345678", "MANUAL")),
        )
        conectividad.conectado = false

        assertEquals(emptyList<Any>(), alimentos.buscar("torta").first())
        assertTrue(alimentos.porCodigoDeBarras("12345678").exceptionOrNull() is ErrorDeAlimento.SinConexion)
    }
}
