package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeNotificacionDeDescanso
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.sesionParaDescanso
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Qué hace el receptor cuando suena la alarma de fin del descanso (D-84). */
@OptIn(ExperimentalCoroutinesApi::class)
class AvisoDeDescansoTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val entrenamientoDao = FakeEntrenamientoDao(FakeOutboxDao())
    private val descansoDao = FakeDescansoDao(entrenamientoDao)
    private val alarma = FakeAlarmaDeDescanso()
    private val notificacion = FakeNotificacionDeDescanso()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val fin = Instant.parse("2026-10-27T18:01:30Z")
    private var ahora = fin

    private fun aviso(dao: DescansoDao = descansoDao) =
        AvisoDeDescanso(dao, alarma, notificacion, sesion, reloj = { ahora }, io = dispatcher)

    @Before
    fun preparar() = runBlocking {
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e1", ID_ALUMNO))
        descansoDao.guardar(DescansoEntity("e1", ID_ALUMNO, "s1", fin.toEpochMilli(), totalSegundos = 90, avisado = false))
    }

    @Test
    fun `al terminar avisa una sola vez y lo deja marcado`() = runTest(dispatcher) {
        aviso().alSonar()
        assertTrue(notificacion.visible)
        assertTrue(descansoDao.filas().single().avisado)

        // La misma alarma entregada de nuevo, o la app que se reabre después, no repiten el aviso.
        ahora = fin.plusSeconds(5)
        aviso().alSonar()
        assertEquals(listOf(FakeNotificacionDeDescanso.MOSTRAR), notificacion.llamadas)
    }

    @Test
    fun `una alarma que llega antes del fin no avisa y se reprograma para el fin`() = runTest(dispatcher) {
        ahora = fin.minusSeconds(20)

        aviso().alSonar()

        assertTrue(notificacion.llamadas.isEmpty())
        assertFalse(descansoDao.filas().single().avisado)
        assertEquals(fin, alarma.programadaPara)
    }

    @Test
    fun `si el descanso se omitio o se registro la serie siguiente no avisa`() = runTest(dispatcher) {
        descansoDao.borrar(ID_ALUMNO)

        aviso().alSonar()

        assertTrue(notificacion.llamadas.isEmpty())
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `si la sesion se finalizo no avisa`() = runTest(dispatcher) {
        entrenamientoDao.finalizar("e1", ID_ALUMNO, finalizadoEnMillis = fin.toEpochMilli())

        aviso().alSonar()

        assertTrue(notificacion.llamadas.isEmpty())
    }

    @Test
    fun `sin sesion o con otra cuenta no avisa el descanso de nadie`() = runTest(dispatcher) {
        sesion.establecer(alumnoId = null)
        aviso().alSonar()

        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        aviso().alSonar()

        assertTrue(notificacion.llamadas.isEmpty())
        assertFalse(descansoDao.filas().single().avisado)
    }

    @Test
    fun `un logout entre marcar y mostrar quita la notificacion en vez de mostrarla`() = runTest(dispatcher) {
        // El logout borra la sesión justo después de que el receptor marcó el descanso.
        val daoConLogout = object : DescansoDao by descansoDao {
            override suspend fun marcarAvisado(alumnoId: String, ahoraMillis: Long): Int =
                descansoDao.marcarAvisado(alumnoId, ahoraMillis).also { sesion.establecer(alumnoId = null) }
        }

        aviso(daoConLogout).alSonar()

        assertEquals(listOf(FakeNotificacionDeDescanso.QUITAR), notificacion.llamadas)
        assertFalse(notificacion.visible)
    }

    @Test
    fun `un logout mientras se publica la notificacion la quita`() = runTest(dispatcher) {
        // La limpieza del logout ya quitó la notificación cuando el receptor la publica.
        notificacion.alMostrar = { sesion.establecer(alumnoId = null) }

        aviso().alSonar()

        assertEquals(listOf(FakeNotificacionDeDescanso.MOSTRAR, FakeNotificacionDeDescanso.QUITAR), notificacion.llamadas)
        assertFalse(notificacion.visible)
    }

    @Test
    fun `si entra otra cuenta mientras se publica no le queda el aviso del anterior`() = runTest(dispatcher) {
        notificacion.alMostrar = { sesion.establecer(alumnoId = ID_OTRO_ALUMNO) }

        aviso().alSonar()

        assertFalse(notificacion.visible)
    }
}
