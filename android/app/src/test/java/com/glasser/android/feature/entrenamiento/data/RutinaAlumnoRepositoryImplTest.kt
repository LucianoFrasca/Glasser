package com.glasser.android.feature.entrenamiento.data

import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.feature.rutinas.data.toEntidades
import com.glasser.android.testutil.FakeRutinaAlumnoApi
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.RutinaDaoQueExigeTransaccion
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.respuestaError
import com.glasser.android.testutil.respuestaOk
import com.glasser.android.testutil.respuestaSinRutina
import com.glasser.android.testutil.rutinaDto
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RutinaAlumnoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeRutinaAlumnoApi()
    private val dao = FakeRutinaDao()
    private val transaccion = TransaccionRegistrada()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)

    private val repositorio = RutinaAlumnoRepositoryImpl(
        api = api,
        dao = RutinaDaoQueExigeTransaccion(dao, transaccion),
        transaccion = transaccion,
        sesion = sesion,
        io = dispatcher,
    )

    private suspend fun cachearVersion1() {
        api.alPedirVigente = { respuestaOk(rutinaDto()) }
        assertTrue(repositorio.sincronizar().isSuccess)
    }

    @Test
    fun `sincronizar con 200 guarda la rutina del alumno sin coach y observar la emite en orden`() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2")) }

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertEquals(listOf(ID_ALUMNO to null), dao.rutinas().map { it.alumnoId to it.coachId })
        val rutina = repositorio.observar().first()
        assertEquals(2, rutina?.version)
        assertEquals(listOf("v2-d1", "v2-d2"), rutina?.dias?.map { it.id })
        assertEquals(listOf("v2-e1", "v2-e2"), rutina?.dias?.first()?.ejercicios?.map { it.id })
    }

    @Test
    fun `una version nueva reemplaza la copia local entera en una sola transaccion`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2")) }
        val transaccionesAntes = transaccion.cantidad

        repositorio.sincronizar()

        assertEquals(transaccionesAntes + 1, transaccion.cantidad)
        assertEquals(listOf("v2-e1", "v2-e2", "v2-e3"), dao.ejercicios().map { it.id })
        assertEquals(listOf(2), dao.rutinas().map { it.version })
    }

    @Test
    fun `sin rutina asignada (204) borra la copia y observar emite null`() = runTest(dispatcher) {
        repositorio.observar().test {
            assertNull(awaitItem())
            cachearVersion1()
            assertEquals(1, awaitItem()?.version)

            api.alPedirVigente = { respuestaSinRutina() }
            assertTrue(repositorio.sincronizar().isSuccess)

            // El DAO falso emite tras cada tabla; Room emitiría una vez al cerrar la transacción.
            assertNull(expectMostRecentItem())
        }
        assertTrue(dao.rutinas().isEmpty())
    }

    @Test
    fun `404 borra la copia y falla con CuentaNoDisponible`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { respuestaError(404, "NO_ENCONTRADO") }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeRutinaAlumno.CuentaNoDisponible)
        assertTrue(dao.rutinas().isEmpty())
        assertTrue(dao.ejercicios().isEmpty())
    }

    @Test
    fun `sin red falla con SinConexion y la copia local queda como estaba`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { throw IOException("sin red") }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeRutinaAlumno.SinConexion)
        assertEquals(1, repositorio.observar().first()?.version)
    }

    @Test
    fun `5xx o 401 fallan con Inesperado y conservan la copia`() = runTest(dispatcher) {
        cachearVersion1()
        for (codigo in listOf(500, 401)) {
            api.alPedirVigente = { respuestaError(codigo) }

            val error = repositorio.sincronizar().exceptionOrNull()

            assertTrue("HTTP $codigo", error is ErrorDeRutinaAlumno.Inesperado)
            assertEquals(1, repositorio.observar().first()?.version)
        }
    }

    @Test
    fun `una respuesta con fecha ilegible falla con Inesperado y no toca la copia`() = runTest(dispatcher) {
        cachearVersion1()
        api.alPedirVigente = { respuestaOk(rutinaDto(version = 2, prefijo = "v2", fechaInicio = "ayer")) }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeRutinaAlumno.Inesperado)
        assertEquals(1, repositorio.observar().first()?.version)
    }

    @Test
    fun `el error no lleva mensaje ni causa del backend`() = runTest(dispatcher) {
        api.alPedirVigente = { respuestaError(500, "ERROR_INTERNO") }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertNull(error?.message)
        assertNull(error?.cause)
    }

    @Test
    fun `sin sesion de alumno falla con Inesperado sin llamar a la red`() = runTest(dispatcher) {
        sesion.establecer(coachId = ID_COACH, alumnoId = null)

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeRutinaAlumno.Inesperado)
        assertEquals(0, api.pedidos)
    }

    @Test
    fun `observar no muestra la copia que cacheo un coach ni la de otro alumno`() = runTest(dispatcher) {
        val delCoach = rutinaDto(prefijo = "c").toEntidades(ID_ALUMNO, ID_COACH)
        val deOtro = rutinaDto(prefijo = "o").toEntidades(ID_OTRO_ALUMNO, coachId = null)
        for (entidades in listOf(delCoach, deOtro)) {
            dao.insertarRutina(entidades.rutina)
            dao.insertarDias(entidades.dias)
            dao.insertarEjercicios(entidades.ejercicios)
        }

        assertNull(repositorio.observar().first())
    }

    @Test
    fun `observar sigue a la sesion y emite null al cerrarla`() = runTest(dispatcher) {
        cachearVersion1()

        repositorio.observar().test {
            assertEquals(1, awaitItem()?.version)

            sesion.establecer(alumnoId = null)
            assertNull(awaitItem())
        }
    }

    @Test
    fun `si la sesion cambio mientras la respuesta estaba en vuelo no escribe nada`() = runTest(dispatcher) {
        api.alPedirVigente = {
            // Logout (y limpieza) mientras el GET estaba en vuelo.
            sesion.establecer(alumnoId = null)
            respuestaOk(rutinaDto())
        }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeRutinaAlumno.Inesperado)
        assertTrue(dao.rutinas().isEmpty())
    }
}
