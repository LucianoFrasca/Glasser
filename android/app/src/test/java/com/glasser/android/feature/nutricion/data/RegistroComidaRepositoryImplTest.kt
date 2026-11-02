package com.glasser.android.feature.nutricion.data

import app.cash.turbine.test
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.sync.CifradorDeCola
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeRegistroComida
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.NuevoAlimentoConsumido
import com.glasser.android.testutil.FakeAlimentoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakePlanAlimentacionDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeRegistroComidaDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.cifradorDeColaDePrueba
import java.security.ProviderException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Registro de comidas offline first (D-103): Room y cola en una transacción, retención de 11 s para
 * deshacer, validaciones del cliente, comida ya registrada, aislamiento por la sesión y lo que se observa
 * del día. La fecha de las pruebas sale del reloj fijo en la zona del celular, así no depende de la máquina.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RegistroComidaRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val outboxDao = FakeOutboxDao()
    private val registroDao = FakeRegistroComidaDao(outboxDao)
    private val planDao = FakePlanAlimentacionDao()
    private val alimentoDao = FakeAlimentoDao(registroDao)
    private val transaccion = TransaccionRegistrada()
    private val programador = FakeProgramadorSync()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val cifrador = cifradorDeColaDePrueba()
    private val json = Json { ignoreUnknownKeys = true }
    private var ahora = Instant.parse("2026-10-28T15:00:00.123Z")
    private val hoy: LocalDate = ahora.atZone(ZoneId.systemDefault()).toLocalDate()

    /** Programaciones hechas con una transacción abierta: siempre tiene que quedar vacía. */
    private val programadoDentro = mutableListOf<String>()

    private fun crearRepositorio(cifrador: CifradorDeCola = this.cifrador) = RegistroComidaRepositoryImpl(
        dao = registroDao,
        planDao = planDao,
        alimentoDao = alimentoDao,
        transaccion = transaccion,
        cola = ColaDeSalida(OutboxDaoQueExigeTransaccion(outboxDao, transaccion), cifrador),
        programador = programador,
        sesion = sesion,
        json = json,
        reloj = { ahora },
        io = dispatcher,
    )

    private val repositorio = crearRepositorio()

    @Before
    fun preparar() = runBlocking {
        programador.alLlamar = { if (transaccion.abiertas > 0) programadoDentro += "programado dentro" }
        guardarPlan(ID_ALUMNO, prefijo = "")
        guardarPlan(ID_OTRO_ALUMNO, prefijo = "otro-")
        // Alimentos guardados en el celular (de una búsqueda): banana y arroz con sus porciones.
        alimentoDao.guardarAlimentos(
            listOf(
                AlimentoEntity(ID_ALUMNO, "a-banana", "Banana", null, "banana", null, "CURADURIA"),
                AlimentoEntity(ID_ALUMNO, "a-arroz", "Arroz", null, "arroz", null, "CURADURIA"),
            ),
        )
        alimentoDao.guardarPorciones(
            listOf(
                porcion("p-banana", "a-banana", Macros(8_900, 110, 2_280, 30)),
                porcion("p-arroz", "a-arroz", Macros(13_000, 270, 2_800, 30)),
                porcion("p-arroz-taza", "a-arroz", Macros(20_000, 400, 4_400, 50)),
            ),
        )
    }

    /** Plan de [alumnoId] para el día de hoy: almuerzo con pollo ×2 y arroz ×1,5, y cena vacía. */
    private suspend fun guardarPlan(alumnoId: String, prefijo: String) {
        planDao.insertarPlan(PlanAlimentacionEntity(alumnoId, "${prefijo}v-2", 2, 0))
        planDao.insertarDias(
            listOf(
                DiaPlanEntity("${prefijo}d-hoy", alumnoId, DiaDeLaSemana.de(hoy).name, 180_000, 12_000, 20_000, 6_000),
                DiaPlanEntity("${prefijo}d-manana", alumnoId, DiaDeLaSemana.de(hoy.plusDays(1)).name, 0, 0, 0, 0),
            ),
        )
        planDao.insertarComidas(
            listOf(
                ComidaPlanificadaEntity("${prefijo}c-almuerzo", "${prefijo}d-hoy", alumnoId, "Almuerzo", orden = 1),
                ComidaPlanificadaEntity("${prefijo}c-desayuno", "${prefijo}d-hoy", alumnoId, "Desayuno", orden = 0),
            ),
        )
        planDao.insertarAlimentos(
            listOf(
                planificado("${prefijo}ap-pollo", "${prefijo}c-almuerzo", alumnoId, 0, "a-pollo", "p-pollo", 200, Macros(33_000, 6_200, 0, 720)),
                planificado("${prefijo}ap-arroz", "${prefijo}c-almuerzo", alumnoId, 1, "a-arroz", "p-arroz", 150, Macros(19_500, 405, 4_200, 45)),
                planificado("${prefijo}ap-cafe", "${prefijo}c-desayuno", alumnoId, 0, "a-cafe", "p-cafe", 100, Macros(200, 0, 0, 0)),
            ),
        )
    }

    /** Sin [macrosPorcion], como lo manda un backend anterior a D-106. */
    private fun planificado(
        id: String, comidaId: String, alumnoId: String, orden: Int, alimentoId: String, porcionId: String, cantidad: Long, macros: Macros,
        macrosPorcion: Macros? = null,
    ) = AlimentoPlanificadoEntity(
        id = id, comidaId = comidaId, alumnoId = alumnoId, orden = orden, alimentoId = alimentoId, nombre = alimentoId,
        marca = null, porcionId = porcionId, porcionDescripcion = "100 g", porcionGramosCentesimas = 10_000,
        cantidadCentesimas = cantidad, kcalCentesimas = macros.kcalCentesimas, proteinasCentesimas = macros.proteinasCentesimas,
        carbohidratosCentesimas = macros.carbohidratosCentesimas, grasasCentesimas = macros.grasasCentesimas,
        porcionKcalCentesimas = macrosPorcion?.kcalCentesimas, porcionProteinasCentesimas = macrosPorcion?.proteinasCentesimas,
        porcionCarbohidratosCentesimas = macrosPorcion?.carbohidratosCentesimas, porcionGrasasCentesimas = macrosPorcion?.grasasCentesimas,
    )

    private fun porcion(id: String, alimentoId: String, macros: Macros, alumnoId: String = ID_ALUMNO) = PorcionAlimentoEntity(
        alumnoId = alumnoId, id = id, alimentoId = alimentoId, orden = 0, descripcion = "100 g", gramosCentesimas = 10_000,
        kcalCentesimas = macros.kcalCentesimas, proteinasCentesimas = macros.proteinasCentesimas,
        carbohidratosCentesimas = macros.carbohidratosCentesimas, grasasCentesimas = macros.grasasCentesimas, base = true,
    )

    private suspend fun registrar(
        comida: String = "c-almuerzo",
        modalidad: ModalidadDeComida = ModalidadDeComida.PLAN_COMPLETO,
        alimentos: List<NuevoAlimentoConsumido>? = null,
        descripcion: String? = null,
        fecha: LocalDate = hoy,
    ): Result<String> = repositorio.registrar(comida, fecha, modalidad, alimentos, descripcion)

    private fun payloadDe(entidadId: String): String = cifrador.descifrar(outboxDao.filas().single { it.entidadId == entidadId })!!

    // ---- Escritura ----

    @Test
    fun planCompletoGuardaElRegistroYUnaFilaRetenida11SegundosEnUnaTransaccion() = runTest(dispatcher) {
        val id = registrar().getOrThrow()

        assertEquals(1, transaccion.cantidad)
        val registro = registroDao.registros().single()
        assertEquals(id, registro.id)
        assertEquals(ID_ALUMNO, registro.alumnoId)
        assertEquals("v-2", registro.versionId)
        assertEquals(hoy.toString(), registro.fecha)
        assertEquals("PLAN_COMPLETO", registro.modalidad)
        assertNull(registro.descripcion)
        assertEquals(listOf("ap-pollo", "ap-arroz"), registro.copiaComida.alimentos.map { it.id })
        val fila = outboxDao.filas().single()
        assertEquals(OperacionDeNutricion.TIPO_COMIDA_REGISTRADA, fila.tipoOperacion)
        assertEquals(OperacionDeNutricion.ENTIDAD_COMIDA, fila.entidad)
        assertEquals(id, fila.entidadId)
        assertEquals(ID_ALUMNO, fila.alumnoId)
        assertEquals(ahora.toEpochMilli() + Duration.ofSeconds(11).toMillis(), fila.elegibleDesdeMillis)
        assertEquals(
            """{"id":"$id","comidaPlanificadaId":"c-almuerzo","fecha":"$hoy","modalidad":"PLAN_COMPLETO","alimentos":null,"descripcion":null}""",
            payloadDe(id),
        )
        // El payload queda cifrado en la base.
        assertTrue(!fila.payload.contains("c-almuerzo"))
        assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas.toList())
        assertEquals(emptyList<String>(), programadoDentro)
    }

    @Test
    fun editadoGuardaLosAlimentosConsumidosEnOrdenYLosMandaConDosDecimales() = runTest(dispatcher) {
        val alimentos = listOf(NuevoAlimentoConsumido("a-pollo", "p-pollo", 200), NuevoAlimentoConsumido("a-arroz", "p-arroz", 75))

        val id = registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = alimentos).getOrThrow()

        assertEquals(listOf("a-pollo" to 0, "a-arroz" to 1), registroDao.consumidos().map { it.alimentoId to it.orden })
        assertEquals(
            """{"id":"$id","comidaPlanificadaId":"c-almuerzo","fecha":"$hoy","modalidad":"EDITADO",""" +
                """"alimentos":[{"alimentoId":"a-pollo","porcionId":"p-pollo","cantidad":2.00},""" +
                """{"alimentoId":"a-arroz","porcionId":"p-arroz","cantidad":0.75}],"descripcion":null}""",
            payloadDe(id),
        )
    }

    @Test
    fun libreGuardaLaDescripcionSinLosEspaciosDeLasPuntas() = runTest(dispatcher) {
        val id = registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "  Empanadas de carne  ").getOrThrow()

        assertEquals("Empanadas de carne", registroDao.registros().single().descripcion)
        assertTrue(payloadDe(id).endsWith(""""alimentos":null,"descripcion":"Empanadas de carne"}"""))
    }

    @Test
    fun cadaRegistroLlevaUnUuidNuevoDelDispositivo() = runTest(dispatcher) {
        val primero = registrar("c-almuerzo").getOrThrow()
        val segundo = registrar("c-desayuno").getOrThrow()

        assertTrue(primero != segundo)
        assertEquals(4, java.util.UUID.fromString(primero).version())
    }

    @Test
    fun unFalloDelKeystoreNoGuardaNadaNiProgramaElEnvio() = runTest(dispatcher) {
        val conKeystoreRoto = crearRepositorio(CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        val resultado = conKeystoreRoto.registrar("c-almuerzo", hoy, ModalidadDeComida.PLAN_COMPLETO, null, null)

        assertTrue(resultado.exceptionOrNull() is ErrorDeRegistroComida.NoSePudoGuardar)
        assertEquals(emptyList<Any>(), registroDao.registros())
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertEquals(emptyList<String>(), programador.llamadas.toList())
    }

    // ---- Validaciones ----

    @Test
    fun laMismaComidaNoSeRegistraDosVecesElMismoDia() = runTest(dispatcher) {
        registrar().getOrThrow()

        val segundo = registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "Otra cosa")

        assertTrue(segundo.exceptionOrNull() is ErrorDeRegistroComida.ComidaYaRegistrada)
        assertEquals(1, registroDao.registros().size)
        assertEquals(1, outboxDao.filas().size)
    }

    @Test
    fun laFechaTieneQueSerDelDiaDeLaSemanaDeLaComidaYEstarEnElRango() = runTest(dispatcher) {
        assertTrue(registrar(fecha = hoy.plusDays(1)).exceptionOrNull() is ErrorDeRegistroComida.FechaNoCorrespondeALaComida)
        // Una semana atrás es el mismo día de la semana y entra; 91 días atrás, no.
        assertTrue(registrar(fecha = hoy.minusDays(7)).isSuccess)
        assertTrue(registrar(fecha = hoy.minusDays(91)).exceptionOrNull() is ErrorDeRegistroComida.FechaFueraDeRango)
        assertTrue(registrar(fecha = hoy.plusDays(7)).exceptionOrNull() is ErrorDeRegistroComida.FechaFueraDeRango)
    }

    @Test
    fun cadaModalidadAceptaSoloSuContenido() = runTest(dispatcher) {
        val banana = listOf(NuevoAlimentoConsumido("a-banana", "p-banana", 100))
        fun error(resultado: Result<String>) = resultado.exceptionOrNull()

        assertTrue(error(registrar(alimentos = banana)) is ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad)
        assertTrue(error(registrar(descripcion = "algo")) is ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad)
        assertTrue(error(registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "   ")) is ErrorDeRegistroComida.DescripcionVacia)
        assertTrue(error(registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "a".repeat(301))) is ErrorDeRegistroComida.DescripcionMuyLarga)
        assertTrue(
            error(registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "pizza\u0000")) is
                ErrorDeRegistroComida.DescripcionConCaracteresNoPermitidos,
        )
        assertTrue(
            error(registrar(modalidad = ModalidadDeComida.LIBRE, descripcion = "pizza", alimentos = banana)) is
                ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad,
        )
        assertTrue(error(registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = emptyList())) is ErrorDeRegistroComida.SinAlimentos)
        assertTrue(
            error(registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = banana, descripcion = "x")) is
                ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad,
        )
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertEquals(0, transaccion.cantidad)
    }

    @Test
    fun losAlimentosNoSeRepitenNiPasanDe20YLaCantidadVaDe001A999999() = runTest(dispatcher) {
        suspend fun reemplazado(alimentos: List<NuevoAlimentoConsumido>) =
            registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = alimentos).exceptionOrNull()

        assertTrue(reemplazado(List(2) { NuevoAlimentoConsumido("a-banana", "p-banana", 100) }) is ErrorDeRegistroComida.AlimentoRepetido)
        assertTrue(reemplazado(List(21) { NuevoAlimentoConsumido("a-$it", "p-$it", 100) }) is ErrorDeRegistroComida.DemasiadosAlimentos)
        assertTrue(reemplazado(listOf(NuevoAlimentoConsumido("a-banana", "p-banana", 0))) is ErrorDeRegistroComida.CantidadFueraDeRango)
        assertTrue(reemplazado(listOf(NuevoAlimentoConsumido("a-banana", "p-banana", 1_000_000))) is ErrorDeRegistroComida.CantidadFueraDeRango)
        assertTrue(registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = listOf(NuevoAlimentoConsumido("a-banana", "p-banana", 999_999))).isSuccess)
    }

    @Test
    fun editadoYReemplazadoSiguenLaReglaDelBackend() = runTest(dispatcher) {
        val comoElPlan = listOf(NuevoAlimentoConsumido("a-pollo", "p-pollo", 200), NuevoAlimentoConsumido("a-arroz", "p-arroz", 150))
        val conBanana = comoElPlan + NuevoAlimentoConsumido("a-banana", "p-banana", 100)

        assertTrue(registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = comoElPlan).exceptionOrNull() is ErrorDeRegistroComida.EditadoSinCambios)
        assertTrue(
            registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = conBanana).exceptionOrNull() is
                ErrorDeRegistroComida.EditadoConAlimentosFueraDeLaComida,
        )
        assertTrue(
            registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = comoElPlan).exceptionOrNull() is
                ErrorDeRegistroComida.ReemplazadoSinAlimentosNuevos,
        )
        // Un alimento menos es un cambio; otra porción también.
        assertTrue(registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = comoElPlan.take(1)).isSuccess)
    }

    @Test
    fun unAlimentoQueNoEsComoElPlanNecesitaSuPorcionGuardadaDeEseAlimento() = runTest(dispatcher) {
        // Más pollo: la porción del pollo no está guardada y el plan no trajo sus macros (backend anterior a D-106).
        val masPollo = listOf(NuevoAlimentoConsumido("a-pollo", "p-pollo", 300), NuevoAlimentoConsumido("a-arroz", "p-arroz", 150))
        // Una porción que es de otro alimento.
        val porcionAjena = listOf(NuevoAlimentoConsumido("a-banana", "p-arroz", 100))

        assertTrue(registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = masPollo).exceptionOrNull() is ErrorDeRegistroComida.AlimentoNoDisponible)
        assertTrue(
            registrar(modalidad = ModalidadDeComida.REEMPLAZADO, alimentos = porcionAjena).exceptionOrNull() is
                ErrorDeRegistroComida.AlimentoNoDisponible,
        )
        assertEquals(emptyList<Any>(), outboxDao.filas())
    }

    /** Merienda de hoy con un yogur MANUAL del coach: el celular nunca lo buscó, pero el plan trae su porción (D-106). */
    private suspend fun guardarMeriendaConPorcionDelPlan() {
        planDao.insertarComidas(listOf(ComidaPlanificadaEntity("c-merienda", "d-hoy", ID_ALUMNO, "Merienda", orden = 2)))
        val porcion = Macros(12_050, 1_000, 1_500, 333)
        planDao.insertarAlimentos(
            listOf(planificado("ap-yogur", "c-merienda", ID_ALUMNO, 0, "a-yogur", "p-yogur", 100, porcion, macrosPorcion = porcion)),
        )
    }

    @Test
    fun unEditadoCambiaLaCantidadDeUnAlimentoDelPlanNuncaBuscadoConLosMacrosDeLaPorcionDelPlan() = runTest(dispatcher) {
        guardarMeriendaConPorcionDelPlan()

        val id = registrar("c-merienda", ModalidadDeComida.EDITADO, listOf(NuevoAlimentoConsumido("a-yogur", "p-yogur", 150))).getOrThrow()

        assertTrue(alimentoDao.porciones().none { it.id == "p-yogur" })
        // 1,5 × porción, con HALF_UP en cada valor: 180,75 kcal / 15 / 22,50 / 4,995 → 5,00.
        val esperado = Macros(18_075, 1_500, 2_250, 500)
        assertEquals(esperado, repositorio.observarRegistros(hoy).first().single { it.id == id }.consumido)
        // Otra versión del plan reemplaza la copia: el consumido sale de la copia de la comida guardada con el registro.
        planDao.borrarAlimentos(ID_ALUMNO)
        planDao.borrarComidas(ID_ALUMNO)
        planDao.borrarDias(ID_ALUMNO)
        planDao.borrarPlan(ID_ALUMNO)
        assertEquals(esperado, repositorio.observarRegistros(hoy).first().single().consumido)
    }

    @Test
    fun laPorcionDelPlanSoloSirveEnSuComidaComoEnElBackend() = runTest(dispatcher) {
        guardarMeriendaConPorcionDelPlan()

        // El backend acepta un alimento que el alumno no ve en su catálogo solo en su comida (D-101).
        val enOtraComida = registrar(
            "c-desayuno",
            ModalidadDeComida.REEMPLAZADO,
            listOf(NuevoAlimentoConsumido("a-yogur", "p-yogur", 100)),
        )

        assertTrue(enOtraComida.exceptionOrNull() is ErrorDeRegistroComida.AlimentoNoDisponible)
        assertEquals(emptyList<Any>(), outboxDao.filas())
    }

    @Test
    fun laFechaAceptaComoMucho16Registros() = runTest(dispatcher) {
        repeat(16) { i ->
            registroDao.insertarRegistro(
                RegistroComidaEntity("r-$i", ID_ALUMNO, "vieja-$i", "v-1", hoy.toString(), "LIBRE", "x", CopiaComida("X", i, emptyList()), 0),
            )
        }

        assertTrue(registrar().exceptionOrNull() is ErrorDeRegistroComida.LimiteDeRegistros)
    }

    // ---- Aislamiento ----

    @Test
    fun elAlumnoSaleDeLaSesionYNoVeNiRegistraComidasDeOtro() = runTest(dispatcher) {
        assertTrue(registrar("otro-c-almuerzo").exceptionOrNull() is ErrorDeRegistroComida.ComidaNoEncontrada)

        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        val delOtro = registrar("otro-c-almuerzo").getOrThrow()

        assertEquals(ID_OTRO_ALUMNO, outboxDao.filas().single().alumnoId)
        assertEquals("otro-v-2", registroDao.registros().single().versionId)
        sesion.establecer(alumnoId = ID_ALUMNO)
        assertEquals(emptyList<Any>(), repositorio.observarRegistros(hoy).first())
        assertTrue(repositorio.deshacer(delOtro).exceptionOrNull() is ErrorDeRegistroComida.NoSePuedeDeshacer)
        assertEquals(1, registroDao.registros().size)
    }

    @Test
    fun sinSesionDeAlumnoNoEscribeNada() = runTest(dispatcher) {
        sesion.establecer(coachId = "coach-1", alumnoId = null)

        assertTrue(registrar().exceptionOrNull() is ErrorDeRegistroComida.SinSesion)
        assertEquals(emptyList<Any>(), outboxDao.filas())
        assertEquals(emptyList<Any>(), repositorio.observarRegistros(hoy).first())
    }

    // ---- Deshacer ----

    @Test
    fun deshacerDentroDeLaVentanaBorraElRegistroSusAlimentosYLaFila() = runTest(dispatcher) {
        val id = registrar(modalidad = ModalidadDeComida.EDITADO, alimentos = listOf(NuevoAlimentoConsumido("a-arroz", "p-arroz", 100))).getOrThrow()
        ahora += Duration.ofSeconds(9)

        assertTrue(repositorio.deshacer(id).isSuccess)

        assertEquals(emptyList<Any>(), registroDao.registros())
        assertEquals(emptyList<Any>(), registroDao.consumidos())
        assertEquals(emptyList<Any>(), outboxDao.filas())
        // Deshacer no encola nada: solo la programación del registro.
        assertEquals(listOf(FakeProgramadorSync.SINCRONIZAR_AHORA), programador.llamadas.toList())
        // La comida se puede volver a registrar.
        assertTrue(registrar().isSuccess)
    }

    @Test
    fun pasadaLaVentanaOYaTomadaPorLaColaNoSeDeshace() = runTest(dispatcher) {
        val id = registrar().getOrThrow()
        ahora += Duration.ofMillis(10_001)

        assertTrue(repositorio.deshacer(id).exceptionOrNull() is ErrorDeRegistroComida.NoSePuedeDeshacer)
        assertEquals(1, registroDao.registros().size)
        assertEquals(1, outboxDao.filas().size)

        // La cola la liberó para enviarla: aunque el reloj vuelva atrás, ya no se deshace.
        ahora -= Duration.ofSeconds(5)
        outboxDao.liberarRetencion(outboxDao.filas().single().seq)
        assertTrue(repositorio.deshacer(id).exceptionOrNull() is ErrorDeRegistroComida.NoSePuedeDeshacer)
        assertEquals(1, registroDao.registros().size)
    }

    // ---- Lo que observa la UI ----

    @Test
    fun elRegistroTraeLosAlimentosDeUnReemplazadoConSuNombreSuPorcionYSusMacros() = runTest(dispatcher) {
        registrar(
            modalidad = ModalidadDeComida.REEMPLAZADO,
            alimentos = listOf(NuevoAlimentoConsumido("a-pollo", "p-pollo", 200), NuevoAlimentoConsumido("a-banana", "p-banana", 150)),
        ).getOrThrow()

        val registro = repositorio.observarRegistros(hoy).first().single()

        assertEquals(listOf("a-pollo", "Banana"), registro.alimentos.map { it.nombre })
        assertEquals(listOf(200L, 150L), registro.alimentos.map { it.cantidadCentesimas })
        val banana = registro.alimentos.last()
        // 1,5 × porción de la banana, con HALF_UP en cada valor.
        assertEquals(Macros(13_350, 165, 3_420, 45), banana.macros)
    }

    @Test
    fun unPlanCompletoYUnaLibreNoTraenAlimentos() = runTest(dispatcher) {
        registrar().getOrThrow()
        registrar("c-desayuno", ModalidadDeComida.LIBRE, descripcion = "Medialunas").getOrThrow()

        assertTrue(repositorio.observarRegistros(hoy).first().all { it.alimentos.isEmpty() })
    }

    @Test
    fun losRegistrosDelDiaTraenAsignadoConsumidoYEstadoDeEnvio() = runTest(dispatcher) {
        val almuerzo = registrar(
            modalidad = ModalidadDeComida.EDITADO,
            alimentos = listOf(NuevoAlimentoConsumido("a-pollo", "p-pollo", 200), NuevoAlimentoConsumido("a-arroz", "p-arroz-taza", 100)),
        ).getOrThrow()
        val desayuno = registrar("c-desayuno", ModalidadDeComida.LIBRE, descripcion = "Medialunas").getOrThrow()

        repositorio.observarRegistros(hoy).test {
            val registros = awaitItem()
            // En el orden de la comida en el plan, no en el de registro.
            assertEquals(listOf(desayuno, almuerzo), registros.map { it.id })
            val libre = registros[0]
            assertEquals(ModalidadDeComida.LIBRE, libre.modalidad)
            assertNull(libre.consumido)
            assertEquals(Macros(200, 0, 0, 0), libre.asignado)
            val editado = registros[1]
            assertEquals("Almuerzo", editado.comidaNombre)
            assertEquals(Macros(52_500, 6_605, 4_200, 765), editado.asignado)
            // Pollo como el plan (330 / 62 / 0 / 7,20) más una taza de arroz (200 / 4 / 44 / 0,50).
            assertEquals(Macros(53_000, 6_600, 4_400, 770), editado.consumido)
            assertEquals(EstadoDeEnvioDeRegistro.PENDIENTE, editado.envio)

            // El backend lo aceptó: la fila se borra.
            outboxDao.borrar(outboxDao.filas().single { it.entidadId == almuerzo }.seq)
            assertEquals(EstadoDeEnvioDeRegistro.ENVIADO, awaitItem().single { it.id == almuerzo }.envio)
            // Lo rechazó: la fila pasa a ERROR.
            outboxDao.marcarError(outboxDao.filas().single { it.entidadId == desayuno }.seq, "HTTP 409 COMIDA_YA_REGISTRADA")
            assertEquals(EstadoDeEnvioDeRegistro.RECHAZADO, awaitItem().single { it.id == desayuno }.envio)
        }
    }

    @Test
    fun lasRechazadasSeCuentanParaElAvisoDeTodasLasFechasYSoloDeLaSesion() = runTest(dispatcher) {
        repositorio.observarRechazadas().test {
            assertEquals(0, awaitItem())
            val almuerzo = registrar().getOrThrow()
            val semanaPasada = registrar("c-desayuno", fecha = hoy.minusDays(7)).getOrThrow()
            expectNoEvents()

            outboxDao.marcarError(outboxDao.filas().single { it.entidadId == almuerzo }.seq, "HTTP 409 COMIDA_YA_REGISTRADA")
            assertEquals(1, awaitItem())
            outboxDao.marcarError(outboxDao.filas().single { it.entidadId == semanaPasada }.seq, "HTTP 409 LIMITE_DE_REGISTROS_DE_COMIDA")
            assertEquals(2, awaitItem())

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertEquals(0, awaitItem())
        }
    }

    @Test
    fun elComparativoUsaLosTotalesDeLaVersionVigenteYNoSumaLasLibres() = runTest(dispatcher) {
        registrar()
        registrar("c-desayuno", ModalidadDeComida.LIBRE, descripcion = "Medialunas")

        val comparativo = repositorio.observarComparativo(hoy).first()

        assertEquals(Macros(180_000, 12_000, 20_000, 6_000), comparativo.asignado)
        assertEquals(Macros(52_500, 6_605, 4_200, 765), comparativo.consumido)
        assertEquals(2, comparativo.comidasRegistradas)
        assertEquals(1, comparativo.comidasLibres)
        // Un día que el plan no incluye no tiene asignado.
        assertNull(repositorio.observarComparativo(hoy.plusDays(2)).first().asignado)
    }

    @Test
    fun unaVersionNuevaDelPlanNoCambiaLoAsignadoDeLoYaRegistrado() = runTest(dispatcher) {
        registrar()
        // El coach publicó otra versión: la copia del plan se reemplaza entera.
        planDao.borrarAlimentos(ID_ALUMNO)
        planDao.borrarComidas(ID_ALUMNO)
        planDao.borrarDias(ID_ALUMNO)
        planDao.borrarPlan(ID_ALUMNO)

        val registro = repositorio.observarRegistros(hoy).first().single()

        assertEquals("v-2", registro.versionId)
        assertEquals(Macros(52_500, 6_605, 4_200, 765), registro.asignado)
        assertEquals(Macros(52_500, 6_605, 4_200, 765), registro.consumido)
    }

    /** [FakeOutboxDao] que falla si se escribe en la cola fuera de una transacción. */
    private class OutboxDaoQueExigeTransaccion(
        private val real: FakeOutboxDao,
        private val transaccion: TransaccionRegistrada,
    ) : OutboxDao by real {
        private fun exigir() = check(transaccion.abiertas > 0) { "Escritura de la cola fuera de una transacción" }

        override suspend fun insertar(fila: OutboxEntity) = exigir().also { real.insertar(fila) }

        override suspend fun borrarRetenida(
            alumnoId: String,
            entidadId: String,
            ahoraMillis: Long,
            margenMillis: Long,
            retencionMaximaMillis: Long,
        ): Int {
            exigir()
            return real.borrarRetenida(alumnoId, entidadId, ahoraMillis, margenMillis, retencionMaximaMillis)
        }
    }
}
