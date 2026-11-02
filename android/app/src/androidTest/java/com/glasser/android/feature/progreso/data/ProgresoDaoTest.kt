package com.glasser.android.feature.progreso.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.database.GlasserDatabase
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Las consultas del progreso (Room v10) contra una base real en memoria: un peso por día, el estado de envío
 * que sale de la cola, el orden de las fotos y los borrados del refresco que no tocan lo que tiene fila en la
 * cola. Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class ProgresoDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var pesoDao: RegistroPesoDao
    private lateinit var fotoDao: FotoProgresoDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GlasserDatabase::class.java).build()
        pesoDao = db.registroPesoDao()
        fotoDao = db.fotoProgresoDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private suspend fun encolar(entidadId: String, estado: String = EstadoOutbox.PENDIENTE, alumnoId: String = alumno) {
        db.outboxDao().insertar(
            OutboxEntity.nueva(alumnoId, "PRUEBA", "PRUEBA", entidadId, "{}", Instant.EPOCH).copy(estado = estado),
        )
    }

    private fun peso(id: String, fecha: String, alumnoId: String = alumno) = RegistroPesoEntity(id, alumnoId, fecha, 725)

    private fun foto(id: String, fecha: String, creadoEn: Long = 1_000L, alumnoId: String = alumno) =
        FotoProgresoEntity(id, alumnoId, fecha, creadoEn, bytesLocal = null)

    @Test
    fun hayUnSoloPesoPorAlumnoYFecha() = runTest {
        pesoDao.insertar(listOf(peso("p-1", "2026-10-28"), peso("p-otro", "2026-10-28", otroAlumno)))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { pesoDao.insertar(listOf(peso("p-2", "2026-10-28"))) }
        }
        assertEquals("p-1", pesoDao.delDia(alumno, "2026-10-28")?.id)
        assertNull(pesoDao.delDia(alumno, "2026-10-27"))
    }

    @Test
    fun losPesosSeLeenDelMasNuevoAlMasViejoConElEstadoDeSuFilaYSoloLosDelAlumno() = runTest {
        pesoDao.insertar(
            listOf(
                peso("p-viejo", "2026-10-20"),
                peso("p-pendiente", "2026-10-28"),
                peso("p-rechazado", "2026-10-25"),
                peso("p-otro", "2026-10-28", otroAlumno),
            ),
        )
        encolar("p-pendiente")
        encolar("p-rechazado", EstadoOutbox.PENDIENTE)
        encolar("p-rechazado", EstadoOutbox.ERROR)
        // Una fila de otro alumno con el mismo id no cuenta.
        encolar("p-viejo", alumnoId = otroAlumno)

        val filas = pesoDao.observar(alumno).first()

        assertEquals(listOf("p-pendiente", "p-rechazado", "p-viejo"), filas.map { it.peso.id })
        assertEquals(listOf(EstadoOutbox.PENDIENTE, EstadoOutbox.ERROR, null), filas.map { it.estadoEnvio })
    }

    @Test
    fun elRefrescoBorraSoloLosPesosEnviadosDelRango() = runTest {
        pesoDao.insertar(
            listOf(
                peso("p-antes", "2026-07-01"),
                peso("p-enviado", "2026-10-20"),
                peso("p-pendiente", "2026-10-21"),
                peso("p-error", "2026-10-22"),
                peso("p-otro", "2026-10-20", otroAlumno),
            ),
        )
        encolar("p-pendiente")
        encolar("p-error", EstadoOutbox.ERROR)

        pesoDao.borrarEnviadosDelRango(alumno, "2026-08-01", "2026-10-31")

        assertEquals(setOf("2026-07-01", "2026-10-21", "2026-10-22"), pesoDao.fechas(alumno).toSet())
        assertEquals(listOf("2026-10-20"), pesoDao.fechas(otroAlumno))
    }

    @Test
    fun elLogoutBorraLosPesosEnviadosDeTodasLasCuentas() = runTest {
        pesoDao.insertar(listOf(peso("p-1", "2026-10-20"), peso("p-2", "2026-10-21"), peso("p-3", "2026-10-20", otroAlumno)))
        encolar("p-2")

        pesoDao.borrarEnviados()

        assertEquals(listOf("2026-10-21"), pesoDao.fechas(alumno))
        assertEquals(emptyList<String>(), pesoDao.fechas(otroAlumno))
    }

    @Test
    fun lasFotosSeOrdenanPorFechaYCreacionConSuEstado() = runTest {
        fotoDao.insertar(
            listOf(
                foto("f-vieja", "2026-10-01"),
                foto("f-hoy-temprano", "2026-10-28", creadoEn = 1_000L),
                foto("f-hoy-tarde", "2026-10-28", creadoEn = 2_000L),
                foto("f-otra", "2026-10-28", alumnoId = otroAlumno),
            ),
        )
        encolar("f-hoy-tarde")
        encolar("f-vieja", EstadoOutbox.ERROR)

        val filas = fotoDao.observar(alumno).first()

        assertEquals(listOf("f-hoy-tarde", "f-hoy-temprano", "f-vieja"), filas.map { it.foto.id })
        assertEquals(listOf(EstadoOutbox.PENDIENTE, null, EstadoOutbox.ERROR), filas.map { it.estadoEnvio })
        assertEquals(3, fotoDao.contar(alumno))
        assertEquals(listOf("f-hoy-temprano"), fotoDao.subidas(alumno).map { it.id })
    }

    @Test
    fun anotarElArchivoSoloTocaLaFotoDelAlumno() = runTest {
        fotoDao.insertar(listOf(foto("f-1", "2026-10-28")))

        assertEquals(0, fotoDao.anotarArchivo("f-1", otroAlumno, 10L))
        assertEquals(1, fotoDao.anotarArchivo("f-1", alumno, 10L))
        assertEquals(10L, fotoDao.foto("f-1", alumno)?.bytesLocal)
        assertNull(fotoDao.foto("f-1", otroAlumno))
    }

    @Test
    fun borrarFotosYElLogoutConservanLasQueTienenFila() = runTest {
        fotoDao.insertar(listOf(foto("f-1", "2026-10-28"), foto("f-2", "2026-10-28"), foto("f-3", "2026-10-28", alumnoId = otroAlumno)))
        encolar("f-2")

        fotoDao.borrar(otroAlumno, listOf("f-1"))
        assertEquals(setOf("f-1", "f-2"), fotoDao.ids(alumno).toSet())

        fotoDao.borrarSubidas()
        assertEquals(listOf("f-2"), fotoDao.todosLosIds())
    }
}
