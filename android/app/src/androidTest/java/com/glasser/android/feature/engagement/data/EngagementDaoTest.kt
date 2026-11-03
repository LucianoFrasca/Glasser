package com.glasser.android.feature.engagement.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.database.GlasserDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Las consultas del engagement (Room v11, D-165) contra una base real en memoria: el aislamiento por coachId y
 * alumnoId, la marca de descarga que distingue "nunca se bajó" de "vacío", las relaciones del tablero y la marca
 * de vista. Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class EngagementDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var tableroDao: TableroDao

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GlasserDatabase::class.java).build()
        tableroDao = db.tableroDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private fun fila(coachId: String, alumnoId: String, orden: Int, nombre: String) =
        TableroAlumnoEntity(coachId, alumnoId, orden, nombre, 2, null, 3, null, false)

    private fun alertaDelTablero(coachId: String, id: String, alumnoId: String, orden: Int = 0) =
        TableroAlertaEntity(coachId, id, alumnoId, orden, "INACTIVIDAD", "ABIERTA", "2026-10-26", 1_000L, null, 3)

    private fun alerta(coachId: String, id: String, alumnoId: String, orden: Int = 0) =
        AlertaAlumnoEntity(coachId, id, alumnoId, orden, "INACTIVIDAD", "ABIERTA", "2026-10-26", 1_000L, null, 3)

    @Test
    fun laRachaEsUnaFilaPorAlumnoQueSeReemplaza() = runTest {
        val rachaDao = db.rachaDao()
        rachaDao.guardar(RachaAlumnoEntity("a", 1, 1, null, false, 1, 1_000L))
        rachaDao.guardar(RachaAlumnoEntity("a", 2, 2, "2026-11-01", true, 2, 2_000L))

        assertEquals(2, rachaDao.observar("a").first()!!.rachaActual)
        assertNull(rachaDao.observar("b").first())
    }

    @Test
    fun unTableroSinFilasConMarcaEsVacioYSinMarcaEsNull() = runTest {
        assertNull(tableroDao.observarTablero("coach-1").first())

        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-1", 1_000L))

        assertTrue(tableroDao.observarTablero("coach-1").first()!!.alumnos.isEmpty())
    }

    @Test
    fun elTableroTraeSusFilasConSusAlertasYNoLasDeOtroCoach() = runTest {
        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-1", 1_000L))
        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-2", 1_000L))
        tableroDao.insertarFilasDelTablero(
            listOf(fila("coach-1", "a", 1, "Bruno"), fila("coach-1", "b", 0, "Ana"), fila("coach-2", "c", 0, "Carla")),
        )
        tableroDao.insertarAlertasDelTablero(
            listOf(alertaDelTablero("coach-1", "al-1", "a"), alertaDelTablero("coach-2", "al-2", "c")),
        )

        val tablero = tableroDao.observarTablero("coach-1").first()!!.toDomain()

        assertEquals(listOf("Ana", "Bruno"), tablero.alumnos.map { it.nombre })
        assertEquals(listOf("al-1"), tablero.alumnos.flatMap { fila -> fila.alertasAbiertas.map { it.id } })
    }

    @Test
    fun reemplazarElTableroDeUnCoachNoTocaElDeOtro() = runTest {
        tableroDao.insertarFilasDelTablero(listOf(fila("coach-1", "a", 0, "Ana"), fila("coach-2", "c", 0, "Carla")))
        tableroDao.insertarAlertasDelTablero(listOf(alertaDelTablero("coach-1", "al-1", "a"), alertaDelTablero("coach-2", "al-2", "c")))
        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-2", 1_000L))

        tableroDao.borrarAlertasDelTablero("coach-1")
        tableroDao.borrarFilasDelTablero("coach-1")

        assertEquals(listOf("Carla"), tableroDao.observarTablero("coach-2").first()!!.alumnos.map { it.alumno.nombre })
        assertEquals(1, tableroDao.observarTablero("coach-2").first()!!.alumnos.single().alertas.size)
    }

    @Test
    fun lasAlertasDeUnAlumnoTienenSuMarcaYSeAnotanVistas() = runTest {
        assertNull(tableroDao.observarAlertas("coach-1", "a").first())
        tableroDao.guardarMarcaDeAlertas(AlertasDescargadasEntity("coach-1", "a", 1_000L))
        tableroDao.insertarAlertas(listOf(alerta("coach-1", "al-1", "a", 0), alerta("coach-1", "al-2", "a", 1)))

        val anotadas = tableroDao.anotarVista("coach-1", "a", "al-2", "VISTA", 5_000L)
        val otroCoach = tableroDao.anotarVista("coach-2", "a", "al-1", "VISTA", 5_000L)

        assertEquals(1, anotadas)
        assertEquals(0, otroCoach)
        val alertas = tableroDao.observarAlertas("coach-1", "a").first()!!.toDomain().alertas
        assertEquals(listOf("ABIERTA", "VISTA"), alertas.map { it.estado.name })
        assertEquals(5_000L, alertas[1].vistaEn?.toEpochMilli())
    }

    @Test
    fun quitarUnaAlertaDelTableroSacaSoloEsa() = runTest {
        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-1", 1_000L))
        tableroDao.insertarFilasDelTablero(listOf(fila("coach-1", "a", 0, "Ana")))
        tableroDao.insertarAlertasDelTablero(listOf(alertaDelTablero("coach-1", "al-1", "a", 0), alertaDelTablero("coach-1", "al-2", "a", 1)))

        tableroDao.quitarAlertaDelTablero("coach-1", "al-1")

        assertEquals(listOf("al-2"), tableroDao.observarTablero("coach-1").first()!!.alumnos.single().alertas.map { it.id })
    }

    @Test
    fun losResumenesSonPorAlumnoYSemanaYSeBorranPorAlumno() = runTest {
        val resumenDao = db.resumenSemanalDao()
        fun resumen(alumnoId: String, semana: String, entrenamientos: Int = 4) =
            ResumenSemanalEntity(alumnoId, semana, "x", entrenamientos, 0, 0L, 0, 0, null, 0, null, 1_000L, 1_000L)
        resumenDao.guardar(resumen("a", "2026-10-26"))
        resumenDao.guardar(resumen("a", "2026-10-26", entrenamientos = 5))
        resumenDao.guardar(resumen("a", "2026-10-19"))
        resumenDao.guardar(resumen("b", "2026-10-26"))

        assertEquals(5, resumenDao.observar("a", "2026-10-26").first()!!.entrenamientos)
        resumenDao.borrar("a", "2026-10-19")
        assertNull(resumenDao.observar("a", "2026-10-19").first())
        resumenDao.borrarDelAlumno("a")
        assertNull(resumenDao.observar("a", "2026-10-26").first())
        assertEquals(4, resumenDao.observar("b", "2026-10-26").first()!!.entrenamientos)
    }

    @Test
    fun elCoachSoloVeElResumenDeUnAlumnoDeSuTablero() = runTest {
        val resumenDao = db.resumenSemanalDao()
        resumenDao.guardar(ResumenSemanalEntity("a", "2026-10-26", "x", 4, 0, 0L, 0, 0, null, 0, -80L, 1_000L, 1_000L))
        tableroDao.insertarFilasDelTablero(listOf(fila("coach-2", "a", 0, "Ana")))

        assertNull(resumenDao.observarDelTablero("coach-1", "a", "2026-10-26").first())

        tableroDao.insertarFilasDelTablero(listOf(fila("coach-1", "a", 0, "Ana")))

        assertEquals(-80L, resumenDao.observarDelTablero("coach-1", "a", "2026-10-26").first()!!.variacionPesoCentesimasKg)
        assertEquals(listOf("a"), resumenDao.alumnos())
    }

    @Test
    fun losAlumnosConCacheSonLosDelTableroYLosDeAlertasDeEseCoach() = runTest {
        tableroDao.insertarFilasDelTablero(listOf(fila("coach-1", "a", 0, "Ana"), fila("coach-2", "c", 0, "Carla")))
        tableroDao.guardarMarcaDeAlertas(AlertasDescargadasEntity("coach-1", "b", 1_000L))
        tableroDao.insertarAlertas(listOf(alerta("coach-1", "al-1", "a"), alerta("coach-2", "al-2", "d")))

        assertEquals(setOf("a", "b"), tableroDao.alumnosConCache("coach-1").toSet())
    }
}
