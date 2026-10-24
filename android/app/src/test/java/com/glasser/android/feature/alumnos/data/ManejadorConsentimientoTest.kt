package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProcesadorOutbox
import com.glasser.android.core.sync.ResultadoProceso
import com.glasser.android.testutil.FakeAlumnoApi
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.alumnoDto
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El consentimiento pasando por la cola real ([ProcesadorOutbox]) con la API falsa. */
@OptIn(ExperimentalCoroutinesApi::class)
class ManejadorConsentimientoTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeAlumnoApi()
    private val dao = FakeOutboxDao()
    private val procesador = ProcesadorOutbox(
        dao = dao,
        sesion = FakeSesionActual(alumnoId = ID_ALUMNO),
        manejadores = setOf(ManejadorConsentimiento(api, Json)),
        json = Json,
        io = dispatcher,
    )

    /** Igual a la fila que escribe `aceptarConsentimiento` y a las que pasa la migración 3→4. */
    private fun encolarConsentimiento(): OutboxEntity = dao.agregar(
        OutboxEntity.nueva(
            alumnoId = ID_ALUMNO,
            tipoOperacion = "CONSENTIMIENTO_ACEPTADO",
            entidad = "ALUMNO",
            entidadId = ID_ALUMNO,
            payload = """{"acepto":true}""",
            creadoEn = Instant.parse("2026-10-23T10:00:00Z"),
        ),
    )

    @Test
    fun `envia acepto true y con 2xx borra la fila`() = runTest(dispatcher) {
        encolarConsentimiento()
        api.alConsentimiento = { alumnoDto(estado = "ACTIVO") }

        val resultado = procesador.procesar()

        assertEquals(ResultadoProceso.TERMINADO, resultado)
        assertTrue(api.consentimientosRecibidos.single().acepto)
        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `409 CONSENTIMIENTO_YA_ACEPTADO se da por enviado`() = runTest(dispatcher) {
        encolarConsentimiento()
        api.alConsentimiento = { throw errorHttp(409, "CONSENTIMIENTO_YA_ACEPTADO") }

        procesador.procesar()

        assertTrue(dao.filas().isEmpty())
    }

    @Test
    fun `un reintento tras una respuesta perdida no duplica el consentimiento`() = runTest(dispatcher) {
        encolarConsentimiento()
        // El backend lo guardó, pero la respuesta se perdió; el reenvío recibe el 409 de inmutable.
        var llamadas = 0
        api.alConsentimiento = {
            llamadas++
            if (llamadas == 1) throw IOException("respuesta perdida")
            throw errorHttp(409, "CONSENTIMIENTO_YA_ACEPTADO")
        }

        assertEquals(ResultadoProceso.REINTENTAR, procesador.procesar())
        assertEquals(1, dao.filas().size)
        assertEquals(ResultadoProceso.TERMINADO, procesador.procesar())

        assertTrue(dao.filas().isEmpty())
        assertEquals(2, api.consentimientosRecibidos.size)
    }

    @Test
    fun `cuenta dada de baja deja la fila en ERROR`() = runTest(dispatcher) {
        val fila = encolarConsentimiento()
        api.alConsentimiento = { throw errorHttp(404, "NO_ENCONTRADO") }

        procesador.procesar()

        assertEquals(EstadoOutbox.ERROR, dao.fila(fila.seq).estado)
    }

    @Test
    fun `un 409 de otro codigo no se toma como ya aplicado`() {
        val manejador = ManejadorConsentimiento(api, Json)

        assertTrue(manejador.yaAplicada(409, "CONSENTIMIENTO_YA_ACEPTADO"))
        assertEquals(false, manejador.yaAplicada(409, "CONFLICTO_CONCURRENCIA"))
        assertEquals(false, manejador.yaAplicada(409, null))
        assertEquals(false, manejador.yaAplicada(400, "CONSENTIMIENTO_YA_ACEPTADO"))
    }
}
