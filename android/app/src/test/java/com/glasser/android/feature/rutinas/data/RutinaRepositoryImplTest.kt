package com.glasser.android.feature.rutinas.data

import app.cash.turbine.test
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.CampoEjercicio
import com.glasser.android.feature.rutinas.domain.DetalleDeValidacion
import com.glasser.android.feature.rutinas.domain.ErrorDeRutina
import com.glasser.android.testutil.FakeRutinaApi
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.ID_OTRO_COACH
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.RutinaDaoQueExigeTransaccion
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.errorHttpConCuerpo
import com.glasser.android.testutil.respuestaError
import com.glasser.android.testutil.respuestaOk
import com.glasser.android.testutil.respuestaSinRutina
import com.glasser.android.testutil.rutinaDto
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class RutinaRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeRutinaApi()
    private val dao = FakeRutinaDao()
    private val transaccion = TransaccionRegistrada()
    private val sesion = FakeSesionActual(coachId = ID_COACH)

    private val repositorio = RutinaRepositoryImpl(
        api = api,
        dao = RutinaDaoQueExigeTransaccion(dao, transaccion),
        transaccion = transaccion,
        sesion = sesion,
        json = Json { ignoreUnknownKeys = true },
        io = dispatcher,
    )

    private val borrador = BorradorRutina(
        listOf(BorradorDia("Pecho", listOf(BorradorEjercicio.nuevo(PRESS_BANCA)))),
    )

    private suspend fun cachearVersion1() {
        api.alPedirVigente = { respuestaOk(rutinaDto()) }
        assertTrue(repositorio.cargar(ID_ALUMNO).isSuccess)
    }

    private fun idsCacheados() = dao.ejercicios().map { it.id }

    // ---- cargar ----

    @Test
    fun `cargar con 200 guarda la version y rutinaVigente la emite en orden`() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2")) }

        val resultado = repositorio.cargar(ID_ALUMNO)

        assertTrue(resultado.isSuccess)
        assertEquals(listOf(ID_ALUMNO), api.vigentesPedidas)
        val rutina = repositorio.rutinaVigente(ID_ALUMNO).first()
        assertEquals(2, rutina?.version)
        assertEquals(listOf("v2-d1", "v2-d2"), rutina?.dias?.map { it.id })
        assertEquals(listOf("v2-e1", "v2-e2"), rutina?.dias?.first()?.ejercicios?.map { it.id })
    }

    @Test
    fun `cargar con 200 reemplaza la version anterior en una transaccion`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2")) }
        val transaccionesAntes = transaccion.cantidad

        repositorio.cargar(ID_ALUMNO)

        assertEquals(transaccionesAntes + 1, transaccion.cantidad)
        assertEquals(listOf("v2-e1", "v2-e2", "v2-e3"), idsCacheados())
        assertEquals(listOf(2), dao.rutinas().map { it.version })
    }

    @Test
    fun `cargar con 204 borra lo cacheado y rutinaVigente emite null`() = runTest(dispatcher) {
        repositorio.rutinaVigente(ID_ALUMNO).test {
            assertNull(awaitItem())
            cachearVersion1()
            assertEquals(1, awaitItem()?.version)

            api.alPedirVigente = { respuestaSinRutina() }
            val resultado = repositorio.cargar(ID_ALUMNO)

            assertTrue(resultado.isSuccess)
            assertNull(expectMostRecentItem())
        }
        assertTrue(dao.rutinas().isEmpty() && dao.dias().isEmpty() && dao.ejercicios().isEmpty())
    }

    @Test
    fun `cargar con 404 borra lo cacheado de ese alumno y falla con AlumnoNoEncontrado`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { alumnoId ->
            if (alumnoId == ID_OTRO_ALUMNO) respuestaOk(rutinaDto(prefijo = "otro")) else respuestaError(404, "NO_ENCONTRADO")
        }
        repositorio.cargar(ID_OTRO_ALUMNO)

        val error = repositorio.cargar(ID_ALUMNO).exceptionOrNull()

        assertTrue(error is ErrorDeRutina.AlumnoNoEncontrado)
        assertNull(repositorio.rutinaVigente(ID_ALUMNO).first())
        assertEquals(listOf(ID_OTRO_ALUMNO), dao.rutinas().map { it.alumnoId })
    }

    @Test
    fun `cargar sin red falla con SinConexion y deja la cache intacta`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { throw IOException("sin red") }

        val error = repositorio.cargar(ID_ALUMNO).exceptionOrNull()

        assertTrue(error is ErrorDeRutina.SinConexion)
        assertEquals(1, repositorio.rutinaVigente(ID_ALUMNO).first()?.version)
        assertEquals(listOf("v1-e1", "v1-e2", "v1-e3"), idsCacheados())
    }

    @Test
    fun `cargar con 400 VALIDACION falla con Validacion y el mensaje del backend`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { respuestaError(400, "VALIDACION") }

        val error = repositorio.cargar(ID_ALUMNO).exceptionOrNull()

        assertTrue(error is ErrorDeRutina.Validacion)
        assertEquals("Mensaje del backend", (error as ErrorDeRutina.Validacion).mensaje)
        assertEquals(1, dao.rutinas().single().version)
    }

    @Test
    fun `cargar con un 400 que no es VALIDACION o un 500 falla con Inesperado`() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaError(400, "BAD_REQUEST") }
        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)

        api.alPedirVigente = { respuestaError(500) }
        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)
    }

    @Test
    fun `cargar con respuesta ilegible falla con Inesperado y deja la cache intacta`() = runTest(dispatcher) {
        cachearVersion1()

        api.alPedirVigente = { throw SerializationException("json roto") }
        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)

        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2", fechaInicio = "ayer")) }
        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)

        api.alPedirVigente = { Response.success<RutinaDto>(200, null) }
        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)

        assertEquals(listOf("v1-e1", "v1-e2", "v1-e3"), idsCacheados())
    }

    // ---- guardar ----

    @Test
    fun `guardar manda el borrador, devuelve la version nueva y reemplaza la cache en una transaccion`() =
        runTest(dispatcher) {
            cachearVersion1()
            api.alGuardar = { _, _ -> rutinaDto(version = 2, prefijo = "v2") }
            val transaccionesAntes = transaccion.cantidad

            val rutina = repositorio.guardar(ID_ALUMNO, borrador).getOrThrow()

            assertEquals(listOf(ID_ALUMNO to borrador.toRequestDto()), api.guardados)
            assertEquals(2, rutina.version)
            assertEquals(transaccionesAntes + 1, transaccion.cantidad)
            assertEquals(rutina, repositorio.rutinaVigente(ID_ALUMNO).first())
            assertEquals(listOf("v2-e1", "v2-e2", "v2-e3"), idsCacheados())
        }

    @Test
    fun `guardar con 400 falla con Validacion, ubica cada detalle y no toca la cache`() = runTest(dispatcher) {
        cachearVersion1()
        api.alGuardar = { _, _ ->
            throw errorHttpConCuerpo(
                400,
                """
                {"codigo":"VALIDACION","mensaje":"Hay datos que no son válidos.","detalles":[
                  {"campo":"dias","mensaje":"La rutina tiene que tener entre 1 y 7 días."},
                  {"campo":"dias[0].nombre","mensaje":"Poné un nombre al día."},
                  {"campo":"dias[1].ejercicios[2].repeticionesMax","mensaje":"Fuera de rango."},
                  {"campo":"dias[1].ejercicios[0].ejercicioId","mensaje":"Elegí un ejercicio del catálogo."}
                ]}
                """.trimIndent(),
            )
        }

        val error = repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull()

        assertTrue(error is ErrorDeRutina.Validacion)
        error as ErrorDeRutina.Validacion
        assertEquals("Hay datos que no son válidos.", error.mensaje)
        assertEquals(
            listOf(
                DetalleDeValidacion(null, null, null, "La rutina tiene que tener entre 1 y 7 días."),
                DetalleDeValidacion(0, null, null, "Poné un nombre al día."),
                DetalleDeValidacion(1, 2, CampoEjercicio.REPETICIONES_MAX, "Fuera de rango."),
                DetalleDeValidacion(1, 0, null, "Elegí un ejercicio del catálogo."),
            ),
            error.detalles,
        )
        assertEquals(listOf("v1-e1", "v1-e2", "v1-e3"), idsCacheados())
    }

    @Test
    fun `guardar con 400 de regla de negocio falla con Validacion sin detalles`() = runTest(dispatcher) {
        api.alGuardar = { _, _ ->
            throw errorHttpConCuerpo(
                400,
                """{"codigo":"VALIDACION","mensaje":"Alguno de los ejercicios elegidos no existe en el catálogo.","detalles":[]}""",
            )
        }

        val error = repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() as ErrorDeRutina.Validacion

        assertEquals("Alguno de los ejercicios elegidos no existe en el catálogo.", error.mensaje)
        assertEquals(emptyList<DetalleDeValidacion>(), error.detalles)
    }

    @Test
    fun `guardar con 400 JSON_INVALIDO falla con Inesperado`() = runTest(dispatcher) {
        api.alGuardar = { _, _ -> throw errorHttp(400, "JSON_INVALIDO") }

        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDeRutina.Inesperado)
    }

    @Test
    fun `guardar con 404 borra la cache de ese alumno y falla con AlumnoNoEncontrado`() = runTest(dispatcher) {
        cachearVersion1()
        api.alGuardar = { _, _ -> throw errorHttp(404, "NO_ENCONTRADO") }

        val error = repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull()

        assertTrue(error is ErrorDeRutina.AlumnoNoEncontrado)
        assertNull(repositorio.rutinaVigente(ID_ALUMNO).first())
        assertTrue(dao.rutinas().isEmpty() && dao.dias().isEmpty() && dao.ejercicios().isEmpty())
    }

    @Test
    fun `guardar con 409 falla con ConflictoDeConcurrencia y no toca la cache`() = runTest(dispatcher) {
        cachearVersion1()
        api.alGuardar = { _, _ -> throw errorHttp(409, "CONFLICTO_CONCURRENCIA") }

        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDeRutina.ConflictoDeConcurrencia)
        assertEquals(listOf("v1-e1", "v1-e2", "v1-e3"), idsCacheados())
    }

    @Test
    fun `guardar sin red falla con SinConexion y no toca la cache`() = runTest(dispatcher) {
        cachearVersion1()
        api.alGuardar = { _, _ -> throw IOException("sin red") }

        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDeRutina.SinConexion)
        assertEquals(1, repositorio.rutinaVigente(ID_ALUMNO).first()?.version)
    }

    // ---- sesión ----

    @Test
    fun `rutinaVigente solo muestra lo que trajo el coach de la sesion actual`() = runTest(dispatcher) {
        cachearVersion1()

        repositorio.rutinaVigente(ID_ALUMNO).test {
            assertEquals(1, awaitItem()?.version)

            sesion.establecer(coachId = ID_OTRO_COACH)
            assertNull(awaitItem())

            sesion.establecer(coachId = null)
            assertNull(awaitItem())

            sesion.establecer(coachId = ID_COACH)
            assertEquals(1, expectMostRecentItem()?.version)
        }
    }

    @Test
    fun `una respuesta que llega despues del logout no se escribe`() = runTest(dispatcher) {
        // Retrofit ya leyó el cuerpo cuando el coach cerró sesión: cancelar las requests no la frena.
        api.alPedirVigente = {
            sesion.establecer(coachId = null)
            respuestaOk(rutinaDto())
        }
        api.alGuardar = { _, _ ->
            sesion.establecer(coachId = null)
            rutinaDto(version = 2, prefijo = "v2")
        }

        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)
        sesion.establecer(coachId = ID_COACH)
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDeRutina.Inesperado)

        assertEquals(listOf(ID_ALUMNO), api.vigentesPedidas)
        assertEquals(1, api.guardados.size)
        assertTrue(dao.rutinas().isEmpty() && dao.dias().isEmpty() && dao.ejercicios().isEmpty())
    }

    @Test
    fun `un 204 o un 404 que llegan con otra sesion no borran la copia de nadie`() = runTest(dispatcher) {
        // La copia que tiene la sesión que entró después (en la práctica, la del mismo alumno, D-58).
        cachearVersion1()
        for (respuesta in listOf(respuestaSinRutina(), respuestaError(404, "NO_ENCONTRADO"))) {
            sesion.establecer(coachId = ID_COACH)
            api.alPedirVigente = {
                sesion.establecer(coachId = ID_OTRO_COACH)
                respuesta
            }

            repositorio.cargar(ID_ALUMNO)

            assertEquals(listOf("v1-e1", "v1-e2", "v1-e3"), idsCacheados())
        }
    }

    @Test
    fun `sin coach en la sesion cargar y guardar fallan con Inesperado sin ir a la red`() = runTest(dispatcher) {
        sesion.establecer(coachId = null)

        assertTrue(repositorio.cargar(ID_ALUMNO).exceptionOrNull() is ErrorDeRutina.Inesperado)
        assertTrue(repositorio.guardar(ID_ALUMNO, borrador).exceptionOrNull() is ErrorDeRutina.Inesperado)
        assertTrue(api.vigentesPedidas.isEmpty() && api.guardados.isEmpty())
    }
}
