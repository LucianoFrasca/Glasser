package com.glasser.android.feature.alumnos.data

import app.cash.turbine.test
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.testutil.FakeAlumnoApi
import com.glasser.android.testutil.FakeAlumnoDao
import com.glasser.android.testutil.FakeConsentimientoOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.alumnoDto
import com.glasser.android.testutil.altaAlumnoResponseDto
import com.glasser.android.testutil.errorHttp
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlumnoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeAlumnoApi()
    private val alumnoDao = FakeAlumnoDao()
    private val outboxDao = FakeConsentimientoOutboxDao()
    private val sesion = FakeSesionActual(coachId = ID_COACH)
    private val instanteFijo = Instant.parse("2026-02-20T12:00:00Z")

    private val repositorio = AlumnoRepositoryImpl(
        api = api,
        transaccion = TransaccionDirecta(),
        alumnoDao = alumnoDao,
        outboxDao = outboxDao,
        sesion = sesion,
        reloj = { instanteFijo },
        io = dispatcher,
    )

    @Test
    fun `altaEInvitacion exitosa devuelve el alumno con la password y lo guarda en Room`() = runTest(dispatcher) {
        api.alAlta = { altaAlumnoResponseDto() }

        val resultado = repositorio.altaEInvitacion("Juan Pérez", "juan@ejemplo.com", null)

        val alta = resultado.getOrNull()
        assertEquals(ID_ALUMNO, alta?.alumno?.id)
        assertEquals("Provisoria123", alta?.passwordProvisoria)
        assertEquals(instanteFijo, alta?.alumno?.creadoEn)
        assertNull(alta?.alumno?.consentimientoEn)
        // Se escribió en Room, con el coachId de la sesión.
        val guardado = alumnoDao.contenido().single()
        assertEquals(ID_ALUMNO, guardado.id)
        assertEquals(ID_COACH, guardado.coachId)
        assertEquals("juan@ejemplo.com", api.altasRecibidas.single().email)
    }

    @Test
    fun `altaEInvitacion con email en uso da EmailEnUso y no toca Room`() = runTest(dispatcher) {
        api.alAlta = { throw errorHttp(409, "EMAIL_EN_USO") }

        val error = repositorio.altaEInvitacion("Juan Pérez", "juan@ejemplo.com", null).exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.EmailEnUso)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `altaEInvitacion sin red da SinConexion`() = runTest(dispatcher) {
        api.alAlta = { throw IOException("sin red") }

        val error = repositorio.altaEInvitacion("Juan", "juan@ejemplo.com", null).exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.SinConexion)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `editar con 404 da NoEncontrado y no toca Room`() = runTest(dispatcher) {
        api.alEditar = { _, _ -> throw errorHttp(404, "NO_ENCONTRADO") }

        val error = repositorio.editar(ID_ALUMNO, "Hernia").exceptionOrNull()

        assertTrue(error is ErrorDeAlumno.NoEncontrado)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `pausar exitoso guarda el alumno actualizado en Room`() = runTest(dispatcher) {
        api.alPausar = { alumnoDto(estado = "PAUSADO") }

        val resultado = repositorio.pausar(ID_ALUMNO)

        assertEquals("PAUSADO", alumnoDao.contenido().single().estado)
        assertTrue(resultado.isSuccess)
    }

    @Test
    fun `sincronizar con lista vacia deja Room vacio`() = runTest(dispatcher) {
        api.alListar = { emptyList() }

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertTrue(alumnoDao.contenido().isEmpty())
    }

    @Test
    fun `sincronizar con tres alumnos reemplaza la copia local`() = runTest(dispatcher) {
        // Había uno viejo del mismo coach que ya no está en el backend: se reemplaza por completo.
        alumnoDao.guardar(alumnoDto(id = "viejo").toEntity(ID_COACH))
        api.alListar = {
            listOf(
                alumnoDto(id = "a", nombre = "Ana"),
                alumnoDto(id = "b", nombre = "Beto"),
                alumnoDto(id = "c", nombre = "Carla", consentimientoEn = "2026-01-20T09:00:00Z"),
            )
        }

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        val ids = alumnoDao.contenido().map { it.id }.toSet()
        assertEquals(setOf("a", "b", "c"), ids)
        val carla = alumnoDao.contenido().first { it.id == "c" }
        assertEquals(Instant.parse("2026-01-20T09:00:00Z").toEpochMilli(), carla.consentimientoEnMillis)
    }

    @Test
    fun `alumnos emite los del coach de la sesion desde Room`() = runTest(dispatcher) {
        alumnoDao.guardar(alumnoDto(id = "a", nombre = "Ana").toEntity(ID_COACH))
        alumnoDao.guardar(alumnoDto(id = "x", nombre = "Otro").toEntity("otro-coach"))

        repositorio.alumnos().test {
            val lista = awaitItem()
            assertEquals(listOf("a"), lista.map { it.id })
        }
    }

    @Test
    fun `aceptarConsentimiento sin conexion igual escribe outbox y alumno en Room`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)
        alumnoDao.guardar(alumnoDto(id = ID_ALUMNO, estado = "INVITADO").toEntity(ID_COACH))
        api.alConsentimiento = { throw IOException("sin red") }

        val resultado = repositorio.aceptarConsentimiento()

        // La red falló, pero la escritura local ya se hizo (regla 2).
        assertTrue(resultado.isFailure)
        assertTrue(resultado.exceptionOrNull() is ErrorDeAlumno.SinConexion)
        val outbox = outboxDao.filas.single()
        assertEquals(ID_ALUMNO, outbox.alumnoId)
        assertEquals(instanteFijo.toEpochMilli(), outbox.creadoEnMillis)
        val alumno = alumnoDao.obtenerPorId(ID_ALUMNO)
        assertEquals(instanteFijo.toEpochMilli(), alumno?.consentimientoEnMillis)
    }

    @Test
    fun `aceptarConsentimiento con backend ok escribe Room y manda acepto true`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = ID_ALUMNO)
        alumnoDao.guardar(alumnoDto(id = ID_ALUMNO, estado = "INVITADO").toEntity(ID_COACH))
        api.alConsentimiento = { alumnoDto(id = ID_ALUMNO, estado = "ACTIVO") }

        val resultado = repositorio.aceptarConsentimiento()

        assertTrue(resultado.isSuccess)
        assertTrue(api.consentimientosRecibidos.single().acepto)
        assertEquals(1, outboxDao.filas.size)
    }
}
