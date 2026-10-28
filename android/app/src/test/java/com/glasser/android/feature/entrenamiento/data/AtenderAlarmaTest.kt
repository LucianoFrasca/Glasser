package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeNotificacionDeDescanso
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.sesionParaDescanso
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** El receptor de la alarma no deja escapar una falla ni avisa por ella (D-84). */
@OptIn(ExperimentalCoroutinesApi::class)
class AtenderAlarmaTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val entrenamientoDao = FakeEntrenamientoDao(FakeOutboxDao())
    private val descansoDao = FakeDescansoDao(entrenamientoDao)
    private val notificacion = FakeNotificacionDeDescanso()
    private val fin = Instant.parse("2026-10-27T18:01:30Z")

    private fun aviso(dao: DescansoDao = descansoDao) = AvisoDeDescanso(
        dao, FakeAlarmaDeDescanso(), notificacion, FakeSesionActual(alumnoId = ID_ALUMNO), reloj = { fin }, io = dispatcher,
    )

    private fun daoQueFallaCon(error: Exception) = object : DescansoDao by descansoDao {
        override suspend fun actual(alumnoId: String): DescansoEntity? = throw error
    }

    @Before
    fun preparar() = runBlocking {
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e1", ID_ALUMNO))
        descansoDao.guardar(DescansoEntity("e1", ID_ALUMNO, "s1", fin.toEpochMilli(), totalSegundos = 90, avisado = false))
    }

    @Test
    fun `sin fallas avisa`() = runTest(dispatcher) {
        atenderAlarma(aviso())

        assertTrue(notificacion.visible)
    }

    @Test
    fun `si Room falla no avisa ni propaga la falla`() = runTest(dispatcher) {
        atenderAlarma(aviso(daoQueFallaCon(IllegalStateException("base no disponible"))))

        assertTrue(notificacion.llamadas.isEmpty())
    }

    @Test
    fun `si publicar la notificacion falla no propaga la falla`() = runTest(dispatcher) {
        notificacion.fallaAlMostrar = SecurityException("permiso revocado")

        atenderAlarma(aviso())

        assertFalse(notificacion.visible)
    }

    @Test
    fun `la cancelacion se propaga`() = runTest(dispatcher) {
        val cancelacion = CancellationException("alcance cancelado")

        try {
            atenderAlarma(aviso(daoQueFallaCon(cancelacion)))
            fail("Tenía que propagar la cancelación")
        } catch (e: CancellationException) {
            // Las corrutinas pueden entregar una copia (recuperación de la traza): se compara el mensaje.
            assertEquals(cancelacion.message, e.message)
        }
        assertTrue(notificacion.llamadas.isEmpty())
    }
}
