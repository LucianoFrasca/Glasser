package com.glasser.android.core.sync

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Cola de salida contra una base Room real en memoria. Corre con emulador: `connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class OutboxDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: OutboxDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"

    private fun fila(entidadId: String, alumnoId: String = alumno) = OutboxEntity.nueva(
        alumnoId = alumnoId,
        tipoOperacion = "CONSENTIMIENTO_ACEPTADO",
        entidad = "ALUMNO",
        entidadId = entidadId,
        payload = """{"acepto":true}""",
        creadoEn = Instant.ofEpochMilli(1_000L),
    )

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.outboxDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun primeraPendienteRespetaElOrdenDeInsercion() = runTest {
        dao.insertar(fila("padre"))
        dao.insertar(fila("hija"))

        val primera = dao.primeraPendiente(alumno)
        assertEquals("padre", primera?.entidadId)

        dao.borrar(primera!!.seq)
        assertEquals("hija", dao.primeraPendiente(alumno)?.entidadId)
    }

    @Test
    fun seqEsCrecienteYNoSeReutilizaTrasBorrar() = runTest {
        dao.insertar(fila("a"))
        val primera = dao.primeraPendiente(alumno)!!
        dao.borrar(primera.seq)

        dao.insertar(fila("b"))

        assertTrue(dao.primeraPendiente(alumno)!!.seq > primera.seq)
    }

    @Test
    fun primeraPendienteSoloDevuelveFilasDelAlumnoYPendientes() = runTest {
        dao.insertar(fila("de-otro", alumnoId = otroAlumno))
        dao.insertar(fila("rechazada"))
        dao.insertar(fila("pendiente"))
        dao.marcarError(dao.primeraPendiente(alumno)!!.seq, "HTTP 400 VALIDACION")

        assertEquals("pendiente", dao.primeraPendiente(alumno)?.entidadId)
        assertEquals("de-otro", dao.primeraPendiente(otroAlumno)?.entidadId)
    }

    @Test
    fun registrarFalloSumaIntentosYConservaElEstado() = runTest {
        dao.insertar(fila("a"))
        val seq = dao.primeraPendiente(alumno)!!.seq

        dao.registrarFallo(seq, "SIN_CONEXION")
        dao.registrarFallo(seq, "HTTP 503")

        val guardada = dao.primeraPendiente(alumno)!!
        assertEquals(2, guardada.intentos)
        assertEquals("HTTP 503", guardada.ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
    }

    @Test
    fun registrarEsperaGuardaElMotivoSinSumarIntentos() = runTest {
        dao.insertar(fila("a"))
        val seq = dao.primeraPendiente(alumno)!!.seq
        dao.registrarFallo(seq, "HTTP 503")

        dao.registrarEspera(seq, "SIN_CONEXION")

        val guardada = dao.primeraPendiente(alumno)!!
        assertEquals(1, guardada.intentos)
        assertEquals("SIN_CONEXION", guardada.ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
    }

    @Test
    fun marcarErrorLaSacaDeLasPendientesSinBorrarla() = runTest {
        dao.insertar(fila("a"))
        dao.marcarError(dao.primeraPendiente(alumno)!!.seq, "HTTP 404 NO_ENCONTRADO")

        assertNull(dao.primeraPendiente(alumno))
        assertEquals(listOf(ConteoPorEstado(EstadoOutbox.ERROR, 1)), dao.observarConteo(alumno).first())
    }

    @Test
    fun observarConteoAgrupaPorEstadoSoloDelAlumnoYEmiteAnteCambios() = runTest {
        dao.insertar(fila("de-otro", alumnoId = otroAlumno))

        dao.observarConteo(alumno).test {
            assertEquals(emptyList<ConteoPorEstado>(), awaitItem())

            dao.insertar(fila("a"))
            assertEquals(listOf(ConteoPorEstado(EstadoOutbox.PENDIENTE, 1)), awaitItem())

            dao.insertar(fila("b"))
            assertEquals(listOf(ConteoPorEstado(EstadoOutbox.PENDIENTE, 2)), awaitItem())

            dao.marcarError(dao.primeraPendiente(alumno)!!.seq, "HTTP 400")
            assertEquals(
                setOf(ConteoPorEstado(EstadoOutbox.PENDIENTE, 1), ConteoPorEstado(EstadoOutbox.ERROR, 1)),
                awaitItem().toSet(),
            )
        }
    }

    @Test(expected = SQLiteConstraintException::class)
    fun elIdDeLaFilaEsUnico() = runTest {
        val repetida = fila("a")
        dao.insertar(repetida)
        dao.insertar(repetida.copy(seq = 0))
    }
}
