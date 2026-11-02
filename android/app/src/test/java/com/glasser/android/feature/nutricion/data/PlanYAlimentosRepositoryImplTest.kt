package com.glasser.android.feature.nutricion.data

import app.cash.turbine.test
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDeCargaDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDePlanAlimentacion
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.NuevoAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.testutil.FakeAlimentoApi
import com.glasser.android.testutil.FakeAlimentoDao
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakePlanAlimentacionAlumnoApi
import com.glasser.android.testutil.FakePlanAlimentacionDao
import com.glasser.android.testutil.FakeRegistroComidaDao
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
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Descarga del plan (reemplazo entero, 204 vacío, macros de la porción), alimentos con lo local primero,
 * "De tu plan", "Usados antes" y carga manual en línea (D-102, D-104, D-106, D-124).
 */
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
    fun elPlanGuardaLosMacrosDeLaPorcionYUnBackendViejoLosDejaEnNull() = runTest(dispatcher) {
        val conPorcion = plan("v-1").let { dto ->
            val comida = dto.dias.single().comidas.single()
            val alimento = comida.alimentos.single().copy(macrosPorcion = MacrosDto(5_000, 150, 900, 75))
            dto.copy(dias = listOf(dto.dias.single().copy(comidas = listOf(comida.copy(alimentos = listOf(alimento))))))
        }
        planApi.respuesta = { Response.success(conPorcion) }

        planes.sincronizar().getOrThrow()
        val alimento = planes.observarDia(DiaDeLaSemana.LUNES).first()!!.dia!!.comidas.single().alimentos.single()
        assertEquals(Macros(5_000, 150, 900, 75), alimento.macrosPorcion)
        // Lo asignado sigue siendo la copia del backend, no cantidad × porción (D-102).
        assertEquals(Macros(10_000, 0, 0, 0), alimento.macros)

        planApi.respuesta = { Response.success(plan("v-2")) }
        planes.sincronizar().getOrThrow()
        assertNull(planes.observarDia(DiaDeLaSemana.LUNES).first()!!.dia!!.comidas.single().alimentos.single().macrosPorcion)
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

    private val outboxDao = FakeOutboxDao()
    private val registroDao = FakeRegistroComidaDao(outboxDao)
    private val alimentoDao = FakeAlimentoDao(registroDao, planDao)
    private val alimentoApi = FakeAlimentoApi()
    private val conectividad = FakeConectividad(conectado = true)
    private val json = Json { ignoreUnknownKeys = true }
    private val alimentos = AlimentoRepositoryImpl(alimentoApi, alimentoDao, transaccion, sesion, conectividad, json, dispatcher)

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
        assertEquals(emptyList<Any>(), alimentos.observarDeTuPlan().first())
        assertEquals(emptyList<Any>(), alimentos.observarUsadosAntes().first())
    }

    // ---- De tu plan y usados antes ----

    private suspend fun guardarLocal(alumnoId: String, vararg ids: String) {
        alimentoDao.guardarAlimentos(ids.map { AlimentoEntity(alumnoId, it, it, null, it, null, "CURADURIA") })
        alimentoDao.guardarPorciones(
            ids.map { PorcionAlimentoEntity(alumnoId, "p-$it", it, 0, "100 g", 10_000, 10_000, 0, 0, 0, base = true) },
        )
    }

    @Test
    fun deTuPlanListaLosGuardadosQueEstanEnElPlanSinRedYConSusPorciones() = runTest(dispatcher) {
        // El plan tiene pan (a-pan); el celular guardó pan y queso de una búsqueda, y otra cuenta también tiene pan.
        planes.sincronizar().getOrThrow()
        guardarLocal(ID_ALUMNO, "a-pan", "a-queso")
        guardarLocal(ID_OTRO_ALUMNO, "a-pan")
        conectividad.conectado = false

        val delPlan = alimentos.observarDeTuPlan().first()

        assertEquals(listOf("a-pan"), delPlan.map { it.id })
        assertEquals(listOf("p-a-pan"), delPlan.single().porciones.map { it.id })
        assertEquals(0, alimentoApi.busquedas.size)
    }

    @Test
    fun deTuPlanSigueALaCopiaDelPlan() = runTest(dispatcher) {
        guardarLocal(ID_ALUMNO, "a-pan")
        alimentos.observarDeTuPlan().test {
            assertEquals(emptyList<Any>(), awaitItem())
            planes.sincronizar().getOrThrow()
            assertEquals(listOf("a-pan"), expectMostRecentItem().map { it.id })
            planApi.respuesta = { respuestaVacia(204) }
            planes.sincronizar().getOrThrow()
            assertEquals(emptyList<Any>(), expectMostRecentItem())
        }
    }

    private suspend fun registrado(id: String, creadoEn: Long, vararg alimentoIds: String) {
        registroDao.insertarRegistro(
            RegistroComidaEntity(id, ID_ALUMNO, "c-$id", "v-1", "2026-10-26", "REEMPLAZADO", null, CopiaComida("Almuerzo", 0, emptyList()), creadoEn),
        )
        registroDao.insertarConsumidos(alimentoIds.mapIndexed { orden, it -> AlimentoConsumidoEntity(id, orden, ID_ALUMNO, it, "p-$it", 100) })
    }

    @Test
    fun usadosAntesVanDelMasRecienteAlMasViejoSinRepetirYHasta10() = runTest(dispatcher) {
        val ids = (1..12).map { "a-%02d".format(it) }
        guardarLocal(ID_ALUMNO, *ids.toTypedArray())
        // a-01 se usó primero y de nuevo al final: cuenta su último uso.
        ids.forEachIndexed { i, id -> registrado("r-$i", creadoEn = 1_000L + i, id) }
        registrado("r-ultimo", creadoEn = 5_000L, "a-01", "no-guardado")

        val usados = alimentos.observarUsadosAntes().first()

        assertEquals(listOf("a-01", "a-12", "a-11", "a-10", "a-09", "a-08", "a-07", "a-06", "a-05", "a-04"), usados.map { it.id })
    }

    // ---- Carga manual ----

    private fun nuevo(
        nombre: String = "  Galletitas de avena ",
        marca: String? = " ",
        codigo: String? = " 7790040123456 ",
        macros: Macros = Macros(45_050, 820, 6_510, 1_700),
    ) = NuevoAlimento(nombre, marca, codigo, macros)

    @Test
    fun crearMandaElAlimentoLimpioConUnaPorcionDe100GramosYLoGuardaConElAlumno() = runTest(dispatcher) {
        val creado = alimentos.crear(nuevo()).getOrThrow()

        assertEquals(
            CrearAlimentoRequestDto(
                nombre = "Galletitas de avena",
                marca = null,
                codigoBarras = "7790040123456",
                porcion = PorcionRequestDto("100 g", 10_000, 45_050, 820, 6_510, 1_700),
            ),
            alimentoApi.creados.single(),
        )
        assertEquals(FuenteDeAlimento.MANUAL, creado.fuente)
        assertEquals(Macros(45_050, 820, 6_510, 1_700), creado.porciones.single().macros)
        assertEquals(listOf(ID_ALUMNO to "a-creado"), alimentoDao.alimentos().map { it.alumnoId to it.id })
        // Queda en el celular: se encuentra sin red, por nombre y por código.
        conectividad.conectado = false
        assertEquals(listOf("a-creado"), alimentos.buscar("galletitas").first().map { it.id })
        assertEquals(creado, alimentos.porCodigoDeBarras("7790040123456").getOrThrow())
    }

    @Test
    fun crearRegistraElCuerpoConDosDecimalesYNullsExplicitos() {
        val cuerpo = CrearAlimentoRequestDto("Queso", null, null, PorcionRequestDto("100 g", 10_000, 0, 50, 1_000_000, 7))

        assertEquals(
            """{"nombre":"Queso","marca":null,"codigoBarras":null,""" +
                """"porcion":{"descripcion":"100 g","gramos":100.00,"kcal":0.00,"proteinas":0.50,"carbohidratos":10000.00,"grasas":0.07}}""",
            Json.encodeToString(CrearAlimentoRequestDto.serializer(), cuerpo),
        )
    }

    @Test
    fun crearValidaAntesDeLaRedConLosLimitesDelBackend() = runTest(dispatcher) {
        suspend fun error(alimento: NuevoAlimento) = alimentos.crear(alimento).exceptionOrNull()

        assertTrue(error(nuevo(nombre = "   ")) is ErrorDeCargaDeAlimento.NombreVacio)
        assertTrue(error(nuevo(nombre = "x".repeat(151))) is ErrorDeCargaDeAlimento.NombreMuyLargo)
        assertTrue(error(nuevo(marca = "m".repeat(101))) is ErrorDeCargaDeAlimento.MarcaMuyLarga)
        assertTrue(error(nuevo(nombre = "Pan‮")) is ErrorDeCargaDeAlimento.TextoConCaracteresNoPermitidos)
        assertTrue(error(nuevo(codigo = "1234567")) is ErrorDeCargaDeAlimento.CodigoInvalido)
        assertTrue(error(nuevo(codigo = "12345678a")) is ErrorDeCargaDeAlimento.CodigoInvalido)
        assertTrue(error(nuevo(macros = Macros(1_000_001, 0, 0, 0))) is ErrorDeCargaDeAlimento.ValorFueraDeRango)
        assertEquals(0, alimentoApi.creados.size)

        // Los bordes entran: 150 y 100 caracteres, valores en 0 y en 10.000, sin código.
        assertTrue(alimentos.crear(nuevo(nombre = "x".repeat(150), marca = "m".repeat(100), codigo = null, macros = Macros(1_000_000, 0, 0, 0))).isSuccess)
    }

    @Test
    fun crearSinConexionFallaAlInstanteSinConsultarNiGuardar() = runTest(dispatcher) {
        conectividad.conectado = false

        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.SinConexion)

        assertEquals(0, alimentoApi.creados.size)
        assertEquals(emptyList<Any>(), alimentoDao.alimentos())
    }

    private fun error400(cuerpo: String) =
        retrofit2.HttpException(Response.error<Any>(400, cuerpo.toResponseBody("application/json".toMediaType())))

    @Test
    fun unCodigoYaCargadoSeDistingueDeOtrosRechazos() = runTest(dispatcher) {
        alimentoApi.alCrear = { throw error400("""{"codigo":"VALIDACION","mensaje":"Ya cargaste un alimento con ese código de barras.","detalles":[]}""") }
        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.CodigoYaCargado)

        // Sin código no puede ser un código repetido.
        assertTrue(alimentos.crear(nuevo(codigo = null)).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)

        alimentoApi.alCrear = {
            throw error400("""{"codigo":"VALIDACION","mensaje":"Hay datos que no son válidos.","detalles":[{"campo":"nombre","mensaje":"x"}]}""")
        }
        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)

        alimentoApi.alCrear = { throw error400("<html>") }
        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)
        assertEquals(emptyList<Any>(), alimentoDao.alimentos())
    }

    @Test
    fun crearConLaRedCortadaOErrorDelServidorNoGuardaNada() = runTest(dispatcher) {
        alimentoApi.alCrear = { throw IOException("se cortó") }
        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.SinConexion)

        alimentoApi.alCrear = { throw retrofit2.HttpException(respuestaVacia<Any>(503)) }
        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)

        assertEquals(emptyList<Any>(), alimentoDao.alimentos())
    }

    @Test
    fun siLaSesionCambiaConLaCargaEnVueloNoSeGuardaEnLaOtraCuenta() = runTest(dispatcher) {
        val original = alimentoApi.alCrear
        alimentoApi.alCrear = { cuerpo ->
            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            original(cuerpo)
        }

        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)

        assertEquals(emptyList<Any>(), alimentoDao.alimentos())
    }

    @Test
    fun unaRespuestaQueNoEsLoCargadoNoSeGuarda() = runTest(dispatcher) {
        val original = alimentoApi.alCrear
        alimentoApi.alCrear = { cuerpo -> original(cuerpo).copy(fuente = "CURADURIA") }

        assertTrue(alimentos.crear(nuevo()).exceptionOrNull() is ErrorDeCargaDeAlimento.Inesperado)

        assertEquals(emptyList<Any>(), alimentoDao.alimentos())
    }
}
