package com.glasser.android.feature.nutricion.data

import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DetalleDeValidacionPlan
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeAlimento
import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.testutil.FakeAlimentoApi
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakePlanAlimentacionCoachApi
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.errorHttpConCuerpo
import com.glasser.android.testutil.respuestaVacia
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/** Plan del coach en línea: precarga (200, 204, 404), guardado (400, 404, 409, red) y búsqueda de alimentos. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanAlimentacionCoachRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakePlanAlimentacionCoachApi()
    private val alimentoApi = FakeAlimentoApi()
    private val sesion = FakeSesionActual(coachId = ID_COACH)
    private val conectividad = FakeConectividad()
    private val json = Json { ignoreUnknownKeys = true }
    private val repositorio = PlanAlimentacionCoachRepositoryImpl(api, alimentoApi, sesion, conectividad, json, dispatcher)

    private fun macros(kcal: Long, p: Long, c: Long, g: Long) = MacrosDto(kcal * 100, p * 100, c * 100, g * 100)

    private fun alimento(id: String, nombre: String, cantidad: Long, porcion: MacrosDto?) = AlimentoPlanificadoDto(
        id = "srv-$id",
        alimentoId = "a-$id",
        nombre = nombre,
        marca = null,
        porcionId = "p-$id",
        porcionDescripcion = "porción",
        porcionGramos = 20_000,
        cantidad = cantidad,
        macros = macros(0, 0, 0, 0),
        macrosPorcion = porcion,
    )

    /** Versión 3, con los días al revés (martes vacío, lunes con el desayuno de la spec) para ver que se ordenan. */
    private fun planDto(macrosDelYogur: MacrosDto? = macros(100, 10, 15, 0)) = PlanAlimentacionDto(
        versionId = "v-3",
        version = 3,
        fechaInicio = "2026-10-12T12:00:00Z",
        dias = listOf(
            DiaPlanDto("srv-martes", "MARTES", macros(0, 0, 0, 0), emptyList()),
            DiaPlanDto(
                id = "srv-lunes",
                diaSemana = "LUNES",
                totales = macros(310, 21, 47, 4),
                comidas = listOf(
                    ComidaPlanificadaDto(
                        id = "srv-desayuno",
                        nombre = "Desayuno",
                        alimentos = listOf(
                            alimento("yogur", "Yogur natural", 150, macrosDelYogur),
                            alimento("avena", "Avena", 100, macros(160, 6, 25, 4)),
                        ),
                    ),
                ),
            ),
        ),
    )

    private suspend fun borradorCargado(): BorradorPlan {
        api.alPedirVigente = { Response.success(planDto()) }
        return BorradorPlan.desde(repositorio.vigente(ID_ALUMNO).getOrThrow())
    }

    // ---- vigente ----

    @Test
    fun conPlanDevuelveLosDiasOrdenadosConClavesLocalesYLosTotalesDeLaSpec() = runTest(dispatcher) {
        api.alPedirVigente = { Response.success(planDto()) }

        val plan = repositorio.vigente(ID_ALUMNO).getOrThrow()!!

        assertEquals(listOf(ID_ALUMNO), api.vigentesPedidas)
        assertEquals(3, plan.version)
        assertEquals(Instant.parse("2026-10-12T12:00:00Z"), plan.fechaInicio)
        assertEquals(listOf(DiaDeLaSemana.LUNES, DiaDeLaSemana.MARTES), plan.dias.map { it.dia })
        val desayuno = plan.dias.first().comidas.single()
        assertEquals(listOf(2L, 3L), desayuno.alimentos.map { it.clave })
        assertEquals(Macros(31_000, 2_100, 4_750, 400), desayuno.totales)
        assertFalse(BorradorPlan.desde(plan).hayCambios)
    }

    @Test
    fun sinPlanEsUnExitoVacio() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaVacia(204) }

        val resultado = repositorio.vigente(ID_ALUMNO)

        assertTrue(resultado.isSuccess)
        assertNull(resultado.getOrThrow())
    }

    @Test
    fun alumnoNoDisponibleYErroresDelServidorAlPrecargar() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaVacia(404) }
        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.AlumnoNoDisponible)

        api.alPedirVigente = { respuestaVacia(500) }
        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.Inesperado)

        // Sin los macros de la porción no se pueden recalcular los totales: no se abre un plan a medias.
        api.alPedirVigente = { Response.success(planDto(macrosDelYogur = null)) }
        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.Inesperado)
    }

    @Test
    fun sinRedFallaAlInstanteYConLaRedCaidaTambienEsSinConexion() = runTest(dispatcher) {
        conectividad.conectado = false
        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.SinConexion)
        assertEquals(emptyList<String>(), api.vigentesPedidas)

        conectividad.conectado = true
        api.alPedirVigente = { throw IOException("timeout") }
        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.SinConexion)
    }

    @Test
    fun sinCoachEnLaSesionNoLlamaALaRed() = runTest(dispatcher) {
        sesion.establecer(coachId = null)

        assertTrue(repositorio.vigente(ID_ALUMNO).exceptionOrNull() is ErrorDePlanCoach.Inesperado)
        assertTrue(repositorio.guardar(ID_ALUMNO, BorradorPlan()).exceptionOrNull() is ErrorDePlanCoach.Inesperado)
        assertEquals(emptyList<String>(), api.vigentesPedidas)
        assertTrue(api.guardados.isEmpty())
    }

    // ---- guardar ----

    @Test
    fun guardarMandaElPlanEnOrdenConNombresLimpiosYDevuelveLaVersionCreada() = runTest(dispatcher) {
        val borrador = borradorCargado().let { b ->
            val desayuno = b.dia(DiaDeLaSemana.LUNES)!!.comidas.single().clave
            b.renombrarComida(DiaDeLaSemana.LUNES, desayuno, "  Desayuno temprano ")
        }
        api.alGuardar = { _, _ -> planDto().copy(versionId = "v-4", version = 4) }

        val guardado = repositorio.guardar(ID_ALUMNO, borrador).getOrThrow()

        assertEquals(4, guardado.version)
        val (alumnoId, cuerpo) = api.guardados.single()
        assertEquals(ID_ALUMNO, alumnoId)
        assertEquals(listOf("LUNES", "MARTES"), cuerpo.dias.map { it.diaSemana })
        val comida = cuerpo.dias.first().comidas.single()
        assertEquals("Desayuno temprano", comida.nombre)
        assertEquals(
            listOf(AlimentoPlanificadoRequestDto("a-yogur", "p-yogur", 150), AlimentoPlanificadoRequestDto("a-avena", "p-avena", 100)),
            comida.alimentos,
        )
        assertEquals(emptyList<Any>(), cuerpo.dias[1].comidas)
        // La cantidad viaja como decimal exacto, nunca como texto ni como Double.
        assertTrue(json.encodeToString(GuardarPlanAlimentacionRequestDto.serializer(), cuerpo).contains("\"cantidad\":1.50"))
    }

    @Test
    fun un400UbicaCadaDetalleEnElDiaLaComidaYElAlimentoEnviados() = runTest(dispatcher) {
        val borrador = borradorCargado()
        val desayuno = borrador.dia(DiaDeLaSemana.LUNES)!!.comidas.single()
        api.alGuardar = { _, _ ->
            throw errorHttpConCuerpo(
                400,
                """{"codigo":"VALIDACION","mensaje":"Revisá el plan.","detalles":[
                    {"campo":"dias[0].comidas[0].alimentos[1].cantidad","mensaje":"La cantidad no puede pasar de 9999.99."},
                    {"campo":"dias[0].comidas[0].nombre","mensaje":"Poné un nombre a la comida."},
                    {"campo":"dias[1]","mensaje":"Indicá el día de la semana."},
                    {"campo":"dias","mensaje":"El plan tiene que tener entre 1 y 7 días."},
                    {"campo":"dias[5].comidas[0]","mensaje":"Fuera del borrador."}
                ]}""",
            )
        }

        val error = repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() as ErrorDePlanCoach.Validacion

        assertEquals("Revisá el plan.", error.mensaje)
        assertEquals(
            listOf(
                DetalleDeValidacionPlan(DiaDeLaSemana.LUNES, desayuno.clave, desayuno.alimentos[1].clave, "La cantidad no puede pasar de 9999.99."),
                DetalleDeValidacionPlan(DiaDeLaSemana.LUNES, desayuno.clave, null, "Poné un nombre a la comida."),
                DetalleDeValidacionPlan(DiaDeLaSemana.MARTES, null, null, "Indicá el día de la semana."),
                DetalleDeValidacionPlan(null, null, null, "El plan tiene que tener entre 1 y 7 días."),
                DetalleDeValidacionPlan(null, null, null, "Fuera del borrador."),
            ),
            error.detalles,
        )
    }

    @Test
    fun un400QueNoEsDeValidacionEsInesperado() = runTest(dispatcher) {
        val borrador = borradorCargado()
        api.alGuardar = { _, _ -> throw errorHttp(400, "JSON_INVALIDO") }

        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.Inesperado)
    }

    @Test
    fun guardarTraduce404409YLaRed() = runTest(dispatcher) {
        val borrador = borradorCargado()

        api.alGuardar = { _, _ -> throw errorHttp(404, "NO_ENCONTRADO") }
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.AlumnoNoDisponible)

        api.alGuardar = { _, _ -> throw errorHttp(409, "CONFLICTO_CONCURRENCIA") }
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.ConflictoDeConcurrencia)

        api.alGuardar = { _, _ -> throw IOException("sin red") }
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.SinConexion)

        api.alGuardar = { _, _ -> throw errorHttp(503) }
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.Inesperado)

        val intentos = api.guardados.size
        conectividad.conectado = false
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDePlanCoach.SinConexion)
        assertEquals(intentos, api.guardados.size)
    }

    // ---- buscarAlimentos ----

    @Test
    fun buscarAlimentosDevuelveLaPaginaConSusPorcionesSinGuardarNada() = runTest(dispatcher) {
        alimentoApi.alBuscar = { _, pagina ->
            AlimentosPaginaDto(
                contenido = listOf(
                    AlimentoDto(
                        id = "a-yogur",
                        nombre = "Yogur natural",
                        marca = null,
                        codigoBarras = null,
                        fuente = "CURADURIA",
                        porciones = listOf(PorcionDto("p-pote", "Pote 200 g", 20_000, 10_000, 1_000, 1_500, 0, base = true)),
                    ),
                ),
                pagina = pagina,
                tamanio = 50,
                totalElementos = 51,
                totalPaginas = 2,
            )
        }

        val pagina = repositorio.buscarAlimentos("  yogur ", 0).getOrThrow()

        assertEquals(listOf("yogur" to 0), alimentoApi.busquedas)
        assertTrue(pagina.hayMas)
        val yogur = pagina.alimentos.single()
        assertEquals(FuenteDeAlimento.GLOBAL, yogur.fuente)
        assertEquals(Macros(10_000, 1_000, 1_500, 0), yogur.porciones.single().macros)
    }

    @Test
    fun buscarAlimentosValidaAntesYSinRedFallaAlInstante() = runTest(dispatcher) {
        assertTrue(repositorio.buscarAlimentos("a".repeat(101), 0).exceptionOrNull() is ErrorDeAlimento.BusquedaInvalida)
        assertTrue(repositorio.buscarAlimentos("yogur", 1001).exceptionOrNull() is ErrorDeAlimento.BusquedaInvalida)
        conectividad.conectado = false
        assertTrue(repositorio.buscarAlimentos("yogur", 0).exceptionOrNull() is ErrorDeAlimento.SinConexion)
        assertTrue(alimentoApi.busquedas.isEmpty())

        conectividad.conectado = true
        alimentoApi.alBuscar = { _, _ -> throw IOException("sin red") }
        assertTrue(repositorio.buscarAlimentos("yogur", 0).exceptionOrNull() is ErrorDeAlimento.SinConexion)
    }
}
